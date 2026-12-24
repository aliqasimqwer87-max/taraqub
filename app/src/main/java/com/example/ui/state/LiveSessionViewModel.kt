package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.TaraqqubRepository
import com.example.data.live.GatewayEvent
import com.example.data.live.TikTokLiveGateway
import com.example.data.model.AnswerVisibilityState
import com.example.data.model.LiveComment
import com.example.data.model.LiveConnectionStatus
import com.example.data.model.MatchedWinner
import com.example.data.model.QueueItem
import com.example.data.model.QueueItemStatus
import com.example.data.model.RoundHistory
import com.example.data.model.RoundMode
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WinnerDisplayMode
import com.example.data.security.SecurePrefs
import com.example.domain.ArabicNormalizer
import com.example.domain.BulkQueueParser
import com.example.domain.LiveMatchEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LiveBoardState(
    val connectionStatus: LiveConnectionStatus = LiveConnectionStatus.DISCONNECTED,
    val connectedUsername: String = "",
    val connectionError: String? = null,
    val activeQueueItemId: String? = null,
    val activeQueueItemInstanceId: String? = null,
    val activeQueueIndex: Int = 0,
    val roundStarted: Boolean = false,
    val roundRunning: Boolean = false,
    val answerVisibility: AnswerVisibilityState = AnswerVisibilityState.MASKED,
    val winners: List<MatchedWinner> = emptyList(),
    val processedCommentsCount: Int = 0,
    val commentsPerSecond: Int = 0,
    val latestCommentPreview: String = "",
    val latestCommentUser: String = "",
    val lastRoundSavedAtMs: Long? = null,
    val currentMode: RoundMode = RoundMode.SIMULATION,
    val simulationBurstMode: Boolean = false,
    val bridgeApiKeySet: Boolean = false,
    val screenPrivacyEnabled: Boolean = false,
    val lastWinnerTimestampMs: Long = 0L,
    val isSavingRound: Boolean = false,
    val isDeletingAccountData: Boolean = false,
    val activeRelayLabel: String = "",
    val activeRelayLatencyMs: Long = 0L,
    val isReconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val winnerDisplayMode: WinnerDisplayMode = WinnerDisplayMode.PYRAMID,
    val streamBrandName: String = "",
    val streamLogoPath: String = ""
)

internal data class QuestionVersion(
    val id: String,
    val instanceId: String
) {
    fun matches(item: QueueItem): Boolean =
        id == item.id && instanceId == item.itemInstanceId.trim()

    fun matches(state: LiveBoardState): Boolean =
        id == state.activeQueueItemId && instanceId == (state.activeQueueItemInstanceId?.trim() ?: "")
}

internal fun resolveActiveQuestionByVersion(
    state: LiveBoardState,
    queue: List<QueueItem>
): QueueItem? {
    if (queue.isEmpty()) return null
    val activeId = state.activeQueueItemId
    if (activeId != null) {
        val activeInstance = state.activeQueueItemInstanceId?.trim() ?: ""
        return queue.firstOrNull { it.id == activeId && it.itemInstanceId.trim() == activeInstance }
    }
    return queue[state.activeQueueIndex.coerceIn(0, queue.lastIndex)]
}

internal suspend fun executeConditionalReveal(
    captured: QuestionVersion,
    isVersionStillCurrent: () -> Boolean,
    markRevealed: suspend (QuestionVersion) -> Result<Unit>
): Boolean {
    if (!isVersionStillCurrent()) return false
    markRevealed(captured)
    return true
}

internal enum class RoundCompletionOutcome {
    COMPLETED,
    ABORTED_BEFORE_SAVE,
    ABORTED_BEFORE_MARK_COMPLETED
}

internal suspend fun executeConditionalRoundCompletion(
    completedVersion: QuestionVersion,
    nextVersion: QuestionVersion?,
    isCompletedStillCurrent: () -> Boolean,
    isNextStillCurrent: () -> Boolean,
    saveRound: suspend () -> Result<Unit>,
    markCompleted: suspend (QuestionVersion) -> Result<Unit>,
    markNextActive: suspend (QuestionVersion) -> Result<Unit>,
    onRoundSaved: () -> Unit
): RoundCompletionOutcome {
    if (!isCompletedStillCurrent()) return RoundCompletionOutcome.ABORTED_BEFORE_SAVE
    val saveResult = saveRound()
    if (saveResult.isSuccess) {
        onRoundSaved()
    }
    if (!isCompletedStillCurrent()) return RoundCompletionOutcome.ABORTED_BEFORE_MARK_COMPLETED
    markCompleted(completedVersion)
    if (nextVersion != null && nextVersion != completedVersion && isNextStillCurrent()) {
        markNextActive(nextVersion)
    }
    return RoundCompletionOutcome.COMPLETED
}

internal sealed interface QueueEngineAction {
    data object None : QueueEngineAction
    data object ClearEngine : QueueEngineAction
    data class BindFreshRound(val item: QueueItem) : QueueEngineAction
}

internal data class QueueReconcileResult(
    val state: LiveBoardState,
    val action: QueueEngineAction
)

/**
 * Pure queue-identity reconciler.
 * Tracks the active question by stable Firestore document ID so deleting earlier items
 * or reordering the active item never desyncs UI from LiveMatchEngine or loses winners.
 * If the active item itself is deleted, stops the round and clears winners so they can
 * never be attributed to a replacement question.
 */
internal fun reconcileActiveQueueState(
    state: LiveBoardState,
    queue: List<QueueItem>
): QueueReconcileResult {
    if (queue.isEmpty()) {
        val needsReset = state.activeQueueItemId != null ||
            state.activeQueueItemInstanceId != null ||
            state.activeQueueIndex != 0 ||
            state.roundRunning ||
            state.roundStarted ||
            state.winners.isNotEmpty() ||
            state.processedCommentsCount > 0
        return if (!needsReset) {
            QueueReconcileResult(state, QueueEngineAction.None)
        } else {
            QueueReconcileResult(
                state = state.copy(
                    activeQueueItemId = null,
                    activeQueueItemInstanceId = null,
                    activeQueueIndex = 0,
                    roundRunning = false,
                    roundStarted = false,
                    answerVisibility = AnswerVisibilityState.MASKED,
                    winners = emptyList(),
                    processedCommentsCount = 0,
                    commentsPerSecond = 0
                ),
                action = QueueEngineAction.ClearEngine
            )
        }
    }

    val currentId = state.activeQueueItemId
    if (currentId != null) {
        val foundIndex = queue.indexOfFirst { it.id == currentId }
        if (foundIndex >= 0) {
            val foundItem = queue[foundIndex]
            val currentInstanceId = state.activeQueueItemInstanceId?.trim() ?: ""
            val foundInstanceId = foundItem.itemInstanceId.trim()
            if (currentInstanceId == foundInstanceId) {
                // Exact same question version (even if shifted due to reorder or deletion of an earlier item)
                val updated = if (foundIndex != state.activeQueueIndex) {
                    state.copy(activeQueueIndex = foundIndex)
                } else {
                    state
                }
                return QueueReconcileResult(updated, QueueEngineAction.None)
            }

            // Same slot_k was overwritten/replaced with a brand-new itemInstanceId:
            // stop the round and clear winners immediately so prior results never bleed into the new question.
            return QueueReconcileResult(
                state = state.copy(
                    activeQueueItemId = foundItem.id,
                    activeQueueItemInstanceId = foundInstanceId,
                    activeQueueIndex = foundIndex,
                    roundRunning = false,
                    roundStarted = false,
                    answerVisibility = AnswerVisibilityState.MASKED,
                    winners = emptyList(),
                    processedCommentsCount = 0,
                    commentsPerSecond = 0
                ),
                action = QueueEngineAction.BindFreshRound(foundItem)
            )
        }

        // Active item was deleted (or queue replaced): stop and clear so winners never bleed across questions
        val replacementIdx = state.activeQueueIndex.coerceIn(0, queue.lastIndex)
        val replacement = queue[replacementIdx]
        return QueueReconcileResult(
            state = state.copy(
                activeQueueItemId = replacement.id,
                activeQueueItemInstanceId = replacement.itemInstanceId.trim(),
                activeQueueIndex = replacementIdx,
                roundRunning = false,
                roundStarted = false,
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                commentsPerSecond = 0
            ),
            action = QueueEngineAction.BindFreshRound(replacement)
        )
    }

    // Initial bind when activeQueueItemId is not yet set
    val safeIdx = state.activeQueueIndex.coerceIn(0, queue.lastIndex)
    val initialItem = queue[safeIdx]
    return QueueReconcileResult(
        state = state.copy(
            activeQueueItemId = initialItem.id,
            activeQueueItemInstanceId = initialItem.itemInstanceId.trim(),
            activeQueueIndex = safeIdx,
            roundStarted = false,
            roundRunning = false,
            answerVisibility = AnswerVisibilityState.MASKED,
            winners = emptyList(),
            processedCommentsCount = 0,
            commentsPerSecond = 0
        ),
        action = QueueEngineAction.BindFreshRound(initialItem)
    )
}

/**
 * Pure state reducer for TikTok Live gateway events.
 * Guarantees transient reconnects/drops never wipe winners or prematurely close the active round.
 */
internal fun applyGatewayEvent(
    state: LiveBoardState,
    event: GatewayEvent,
    userInitiatedDisconnect: Boolean
): LiveBoardState = when (event) {
    GatewayEvent.Connecting -> state.copy(
        connectionStatus = LiveConnectionStatus.CONNECTING,
        connectionError = null,
        isReconnecting = false,
        reconnectAttempt = 0
    )
    is GatewayEvent.Reconnecting -> state.copy(
        connectionStatus = LiveConnectionStatus.CONNECTING,
        connectionError = event.message,
        isReconnecting = true,
        reconnectAttempt = event.attempt,
        commentsPerSecond = 0
    )
    is GatewayEvent.ConnectedLive -> state.copy(
        connectionStatus = LiveConnectionStatus.CONNECTED_LIVE,
        connectedUsername = event.username,
        currentMode = RoundMode.LIVE,
        simulationBurstMode = false,
        connectionError = null,
        activeRelayLabel = event.relayLabel,
        activeRelayLatencyMs = event.latencyMs,
        isReconnecting = false,
        reconnectAttempt = 0
    )
    is GatewayEvent.ConnectedSimulation -> state.copy(
        connectionStatus = LiveConnectionStatus.CONNECTED_SIMULATION,
        connectedUsername = event.username,
        currentMode = RoundMode.SIMULATION,
        connectionError = null,
        activeRelayLabel = "تجربة محلية",
        activeRelayLatencyMs = 0L,
        isReconnecting = false,
        reconnectAttempt = 0
    )
    GatewayEvent.Disconnected -> state.copy(
        connectionStatus = LiveConnectionStatus.DISCONNECTED,
        roundRunning = if (userInitiatedDisconnect) false else state.roundRunning,
        commentsPerSecond = 0,
        activeRelayLabel = "",
        activeRelayLatencyMs = 0L,
        isReconnecting = false,
        reconnectAttempt = 0
    )
    is GatewayEvent.Error -> state.copy(
        connectionStatus = LiveConnectionStatus.ERROR,
        connectionError = event.message,
        commentsPerSecond = 0,
        activeRelayLabel = "",
        activeRelayLatencyMs = 0L,
        isReconnecting = false,
        reconnectAttempt = 0
    )
}

class LiveSessionViewModel(
    private val userId: String,
    private val displayName: String,
    private val email: String,
    private val initialTiktokUsername: String,
    private val repository: TaraqqubRepository,
    private val liveGateway: TikTokLiveGateway,
    private val securePrefs: SecurePrefs
) : ViewModel() {

    private val matchEngine = LiveMatchEngine()

    // Bounded non-blocking channel guarantees zero OOM & zero collector stall under live floods
    private val commentChannel = Channel<LiveComment>(
        capacity = 2048,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val _liveState = MutableStateFlow(
        LiveBoardState(
            connectedUsername = ArabicNormalizer.sanitizeTikTokUsername(initialTiktokUsername),
            bridgeApiKeySet = securePrefs.getBridgeApiKey().isNotBlank(),
            screenPrivacyEnabled = securePrefs.isScreenPrivacyEnabled(),
            winnerDisplayMode = securePrefs.getWinnerDisplayMode(),
            streamBrandName = securePrefs.getStreamBrandName(),
            streamLogoPath = securePrefs.getStreamLogoPath()
        )
    )
    val liveState: StateFlow<LiveBoardState> = _liveState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile()
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "تعذّر تحميل بيانات الحساب") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val queueState: StateFlow<UiState<List<QueueItem>>> = repository.observeQueue()
        .map<List<QueueItem>, UiState<List<QueueItem>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "تعذّر تحميل طابور الإجابات") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val roundsState: StateFlow<UiState<List<RoundHistory>>> = repository.observeRounds()
        .map<List<RoundHistory>, UiState<List<RoundHistory>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "تعذّر تحميل سجل الجولات") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val consumerErrorHandler = CoroutineExceptionHandler { _, _ ->
        _messages.tryEmit("حدث خطأ غير متوقع أثناء معالجة التعليقات — تم الحفاظ على الجلسة")
    }

    private val roundTransitionLock = Any()

    @Volatile
    private var activeRoundGeneration: Long = 0L

    @Volatile
    private var userRequestedDisconnect: Boolean = false

    init {
        viewModelScope.launch {
            val result = repository.ensureProfileExists(displayName, email, initialTiktokUsername)
            result.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر تهيئة ملف الحساب")
            }
            repository.pruneExpiredRounds()
        }
        startCommentConsumer()
        observeGatewayEvents()
        observeQueueReconciliation()
    }

    private fun observeQueueReconciliation() {
        viewModelScope.launch {
            queueState.collect { state ->
                if (state is UiState.Success) {
                    val list = state.data
                    val smartArabic = currentProfile().smartArabicMatch
                    synchronized(roundTransitionLock) {
                        val current = _liveState.value
                        val reconciled = reconcileActiveQueueState(current, list)
                        when (val action = reconciled.action) {
                            QueueEngineAction.None -> {
                                if (reconciled.state != current) {
                                    _liveState.value = reconciled.state
                                }
                            }
                            QueueEngineAction.ClearEngine -> {
                                activeRoundGeneration = matchEngine.clearRound()
                                _liveState.value = reconciled.state
                            }
                            is QueueEngineAction.BindFreshRound -> {
                                activeRoundGeneration = matchEngine.startRound(
                                    itemId = action.item.id,
                                    itemInstanceId = action.item.itemInstanceId.trim(),
                                    rawAnswers = action.item.answers,
                                    smartArabicMatch = smartArabic
                                )
                                _liveState.value = reconciled.state
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Thread-safe, ultra-smooth consumer:
     * - Evaluates every comment on Dispatchers.Default in deterministic arrival order
     * - Reads authoritative round generation, winner list, and processed counter atomically from LiveMatchEngine
     * - Rejects stale flushes from prior round generations so resets/switches never bleed data
     * - Emits IMMEDIATELY whenever a new winner matches; throttles non-winner telemetry to ~10Hz (100ms)
     */
    private fun startCommentConsumer() {
        viewModelScope.launch(Dispatchers.Default + consumerErrorHandler) {
            var lastUiFlushNano = System.nanoTime()
            var windowStartNano = lastUiFlushNano
            var windowComments = 0
            var latestCps = 0
            var lastObservedGeneration = activeRoundGeneration

            for (comment in commentChannel) {
                val nowNano = System.nanoTime()
                val currentGen = activeRoundGeneration
                if (currentGen != lastObservedGeneration) {
                    lastObservedGeneration = currentGen
                    windowComments = 0
                    latestCps = 0
                    windowStartNano = nowNano
                    lastUiFlushNano = nowNano
                }

                windowComments++
                if (nowNano - windowStartNano >= 1_000_000_000L) {
                    latestCps = windowComments
                    windowComments = 0
                    windowStartNano = nowNano
                }

                val stateSnapshot = _liveState.value
                val result = if (stateSnapshot.roundRunning) {
                    matchEngine.processCommentWithSnapshot(comment)
                } else {
                    null
                }

                val hasNewWinner = result?.matchedWinner != null
                val shouldFlush = hasNewWinner || (nowNano - lastUiFlushNano) >= 100_000_000L
                if (shouldFlush) {
                    val flushUser = comment.displayName.ifBlank { comment.uniqueUsername }
                    val isSpoilerHidden = stateSnapshot.answerVisibility == AnswerVisibilityState.MASKED
                    val flushPreview = if (hasNewWinner && isSpoilerHidden) {
                        "إجابة صحيحة (مخفية)"
                    } else {
                        comment.text.take(40)
                    }
                    val flushCps = latestCps
                    val winnerTime = if (hasNewWinner) System.currentTimeMillis() else 0L
                    lastUiFlushNano = nowNano

                    _liveState.update { current ->
                        if (result == null) {
                            current.copy(
                                commentsPerSecond = if (current.roundRunning) flushCps else 0,
                                latestCommentUser = flushUser,
                                latestCommentPreview = flushPreview
                            )
                        } else if (
                            !current.roundRunning ||
                            result.generation != activeRoundGeneration ||
                            (result.itemId != null && result.itemId != current.activeQueueItemId) ||
                            (result.itemId != null && (result.itemInstanceId ?: "") != (current.activeQueueItemInstanceId?.trim() ?: ""))
                        ) {
                            // Stale evaluation from before pause/reset/question switch/slot replace — discard safely
                            current
                        } else {
                            current.copy(
                                processedCommentsCount = result.processedCommentsCount,
                                commentsPerSecond = flushCps,
                                winners = result.winnersSnapshot ?: current.winners,
                                latestCommentUser = flushUser,
                                latestCommentPreview = flushPreview,
                                lastWinnerTimestampMs = if (hasNewWinner) winnerTime else current.lastWinnerTimestampMs
                            )
                        }
                    }
                }
            }
        }

        viewModelScope.launch(consumerErrorHandler) {
            liveGateway.comments.collect { comment ->
                commentChannel.trySend(comment)
            }
        }
    }

    private fun observeGatewayEvents() {
        viewModelScope.launch {
            liveGateway.statusEvents.collect { event ->
                _liveState.update { state ->
                    applyGatewayEvent(
                        state = state,
                        event = event,
                        userInitiatedDisconnect = userRequestedDisconnect
                    )
                }
            }
        }
    }

    private fun currentQueueItems(): List<QueueItem> =
        (queueState.value as? UiState.Success)?.data.orEmpty()

    private fun currentProfile(): UserProfile =
        (profileState.value as? UiState.Success)?.data ?: UserProfile(
            userId = userId,
            displayName = displayName,
            email = email,
            tiktokUsername = _liveState.value.connectedUsername
        )

    fun currentActiveItem(): QueueItem? {
        val list = currentQueueItems()
        return resolveActiveQuestionByVersion(_liveState.value, list)
    }

    private fun isVersionPresentInQueue(version: QuestionVersion): Boolean =
        currentQueueItems().any { version.matches(it) }

    fun connectLiveStream(usernameInput: String) {
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(usernameInput)
        if (!ArabicNormalizer.isValidTikTokUsername(cleanUser)) {
            _messages.tryEmit("اكتب اسم حسابك على تيك توك بشكل صحيح")
            return
        }
        val profile = currentProfile()
        val apiKey = securePrefs.getBridgeApiKey()
        userRequestedDisconnect = false
        _liveState.update { it.copy(connectedUsername = cleanUser, connectionError = null, isReconnecting = false) }
        liveGateway.connectLive(cleanUser, profile.wssBridgeUrl, apiKey)
        viewModelScope.launch {
            repository.updateProfileSettings(mapOf("tiktokUsername" to cleanUser))
        }
    }

    fun startSimulationStream(usernameInput: String, burstMode: Boolean = false) {
        userRequestedDisconnect = false
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(usernameInput)
            .ifBlank { currentProfile().tiktokUsername.ifBlank { "taraqqub_live" } }
        _liveState.update {
            it.copy(
                connectedUsername = cleanUser,
                simulationBurstMode = burstMode,
                connectionError = null,
                isReconnecting = false
            )
        }
        liveGateway.startSimulation(
            username = cleanUser,
            activeAnswersProvider = { currentActiveItem()?.answers.orEmpty() },
            scope = viewModelScope,
            burstMode = burstMode
        )
        val active = currentActiveItem()
        if (active != null) {
            startFreshRoundInternal(active, running = true)
        } else {
            _messages.tryEmit("أضف إجابة واحدة على الأقل في طابور الـ 40 إجابة أولاً")
        }
    }

    fun disconnectStream() {
        userRequestedDisconnect = true
        liveGateway.disconnect()
        _liveState.update {
            it.copy(
                roundRunning = false,
                commentsPerSecond = 0,
                isReconnecting = false,
                reconnectAttempt = 0
            )
        }
    }

    private fun startFreshRoundInternal(item: QueueItem, running: Boolean) {
        val list = currentQueueItems()
        val idx = list.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: 0
        val smartArabic = currentProfile().smartArabicMatch
        val instanceId = item.itemInstanceId.trim()
        synchronized(roundTransitionLock) {
            activeRoundGeneration = matchEngine.startRound(
                itemId = item.id,
                itemInstanceId = instanceId,
                rawAnswers = item.answers,
                smartArabicMatch = smartArabic
            )
            _liveState.update {
                it.copy(
                    activeQueueItemId = item.id,
                    activeQueueItemInstanceId = instanceId,
                    activeQueueIndex = idx,
                    roundStarted = running,
                    roundRunning = running,
                    answerVisibility = AnswerVisibilityState.MASKED,
                    winners = emptyList(),
                    processedCommentsCount = 0,
                    commentsPerSecond = 0
                )
            }
        }
        if (running) {
            viewModelScope.launch {
                repository.updateQueueItem(item.id, status = QueueItemStatus.ACTIVE)
            }
        }
    }

    /**
     * Starts a fresh round if the active question has not started yet,
     * OR resumes a paused round for the exact same question VERSION (id + itemInstanceId)
     * WITHOUT wiping winners or counters.
     */
    fun startOrResumeRound() {
        val active = currentActiveItem()
        if (active == null) {
            _messages.tryEmit("أضف إجابة واحدة على الأقل في طابور الـ 40 إجابة أولاً")
            return
        }
        val canResume = synchronized(roundTransitionLock) {
            val state = _liveState.value
            val activeInstance = active.itemInstanceId.trim()
            if (
                state.roundStarted &&
                (state.activeQueueItemInstanceId?.trim() ?: "") == activeInstance &&
                matchEngine.hasActiveRoundFor(active.id, activeInstance)
            ) {
                _liveState.update { it.copy(roundRunning = true) }
                true
            } else {
                false
            }
        }
        if (canResume) {
            viewModelScope.launch {
                repository.updateQueueItem(active.id, status = QueueItemStatus.ACTIVE)
            }
            return
        }
        startFreshRoundInternal(active, running = true)
    }

    fun pauseRound() {
        synchronized(roundTransitionLock) {
            _liveState.update { it.copy(roundRunning = false, commentsPerSecond = 0) }
        }
    }

    fun resetCurrentRound() {
        val active = currentActiveItem()
        val smartArabic = currentProfile().smartArabicMatch
        val list = currentQueueItems()
        synchronized(roundTransitionLock) {
            if (active != null) {
                val idx = list.indexOfFirst { it.id == active.id }.takeIf { it >= 0 } ?: 0
                val instanceId = active.itemInstanceId.trim()
                activeRoundGeneration = matchEngine.startRound(
                    itemId = active.id,
                    itemInstanceId = instanceId,
                    rawAnswers = active.answers,
                    smartArabicMatch = smartArabic
                )
                _liveState.update {
                    it.copy(
                        activeQueueItemId = active.id,
                        activeQueueItemInstanceId = instanceId,
                        activeQueueIndex = idx,
                        roundStarted = it.roundRunning,
                        answerVisibility = AnswerVisibilityState.MASKED,
                        winners = emptyList(),
                        processedCommentsCount = 0,
                        commentsPerSecond = 0
                    )
                }
            } else {
                activeRoundGeneration = matchEngine.clearRound()
                _liveState.update {
                    it.copy(
                        activeQueueItemId = null,
                        activeQueueItemInstanceId = null,
                        activeQueueIndex = 0,
                        roundStarted = false,
                        roundRunning = false,
                        answerVisibility = AnswerVisibilityState.MASKED,
                        winners = emptyList(),
                        processedCommentsCount = 0,
                        commentsPerSecond = 0
                    )
                }
            }
        }
    }

    fun toggleRevealAnswer() {
        val revealCapture: Pair<AnswerVisibilityState, QuestionVersion?> = synchronized(roundTransitionLock) {
            val current = _liveState.value
            val active = resolveActiveQuestionByVersion(current, currentQueueItems())
            if (current.activeQueueItemId != null && active == null) {
                // Slot was replaced/deleted and reconciliation has not finished yet — do not touch the new question.
                return@synchronized null
            }
            val next = when (current.answerVisibility) {
                AnswerVisibilityState.REVEALED -> AnswerVisibilityState.MASKED
                AnswerVisibilityState.MASKED, AnswerVisibilityState.PEEKING -> AnswerVisibilityState.REVEALED
            }
            _liveState.value = current.copy(answerVisibility = next)
            val version = active?.let { QuestionVersion(it.id, it.itemInstanceId.trim()) }
            next to version
        } ?: return

        val (next, captured) = revealCapture
        if (next == AnswerVisibilityState.REVEALED && captured != null) {
            viewModelScope.launch {
                executeConditionalReveal(
                    captured = captured,
                    isVersionStillCurrent = {
                        synchronized(roundTransitionLock) {
                            captured.matches(_liveState.value) && isVersionPresentInQueue(captured)
                        }
                    },
                    markRevealed = { version ->
                        repository.updateQueueItem(
                            itemId = version.id,
                            status = QueueItemStatus.REVEALED,
                            expectedInstanceId = version.instanceId
                        )
                    }
                )
            }
        }
    }

    fun setPeeking(peeking: Boolean) {
        _liveState.update { state ->
            if (state.answerVisibility == AnswerVisibilityState.REVEALED) state
            else state.copy(
                answerVisibility = if (peeking) AnswerVisibilityState.PEEKING else AnswerVisibilityState.MASKED
            )
        }
    }

    fun completeRoundAndAdvance() {
        val list = currentQueueItems()
        if (list.isEmpty()) return
        val smartArabic = currentProfile().smartArabicMatch
        val mode = _liveState.value.currentMode
        val streamUser = _liveState.value.connectedUsername.ifBlank { currentProfile().tiktokUsername }

        // Atomically verify exact (id + itemInstanceId) identity and snapshot completed round before advancing.
        val transition = synchronized(roundTransitionLock) {
            val current = _liveState.value
            if (current.isSavingRound) return
            val snapshot = matchEngine.getSnapshot()
            val expectedId = snapshot.itemId ?: current.activeQueueItemId ?: return
            val expectedInstance = if (snapshot.itemId != null) {
                snapshot.itemInstanceId?.trim() ?: ""
            } else {
                current.activeQueueItemInstanceId?.trim() ?: ""
            }
            val expectedVersion = QuestionVersion(expectedId, expectedInstance)
            val resolvedIdx = list.indexOfFirst { expectedVersion.matches(it) }
            if (resolvedIdx < 0) {
                // Slot was replaced/deleted before completion could run — abort without saving empty round
                // or touching the new question.
                return
            }
            val resolvedCompleted = list[resolvedIdx]
            val sameStateAndSnapshot = (snapshot.itemId == null || expectedVersion.matches(current))
            val safeWinners = if (sameStateAndSnapshot) snapshot.winners else emptyList()
            val safeProcessed = if (sameStateAndSnapshot) snapshot.processedCommentsCount else 0

            val targetNextIdx = if (resolvedIdx + 1 < list.size) resolvedIdx + 1 else 0
            val targetNextItem = list[targetNextIdx]
            val nextVersion = QuestionVersion(targetNextItem.id, targetNextItem.itemInstanceId.trim())
            val wasRunning = current.roundRunning

            activeRoundGeneration = matchEngine.startRound(
                itemId = nextVersion.id,
                itemInstanceId = nextVersion.instanceId,
                rawAnswers = targetNextItem.answers,
                smartArabicMatch = smartArabic
            )
            _liveState.value = current.copy(
                isSavingRound = true,
                activeQueueItemId = nextVersion.id,
                activeQueueItemInstanceId = nextVersion.instanceId,
                activeQueueIndex = targetNextIdx,
                roundStarted = wasRunning,
                roundRunning = wasRunning,
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                commentsPerSecond = 0
            )
            CompletedRoundTransition(
                completedItem = resolvedCompleted,
                completedVersion = expectedVersion,
                completedIdx = resolvedIdx,
                winners = safeWinners,
                processedCount = safeProcessed,
                nextIdx = targetNextIdx,
                nextVersion = nextVersion
            )
        }

        viewModelScope.launch {
            try {
                executeConditionalRoundCompletion(
                    completedVersion = transition.completedVersion,
                    nextVersion = transition.nextVersion,
                    isCompletedStillCurrent = { isVersionPresentInQueue(transition.completedVersion) },
                    isNextStillCurrent = {
                        synchronized(roundTransitionLock) {
                            transition.nextVersion.matches(_liveState.value) &&
                                isVersionPresentInQueue(transition.nextVersion)
                        }
                    },
                    saveRound = {
                        repository.saveCompletedRound(
                            promptLabel = transition.completedItem.promptLabel.ifBlank { "السؤال ${transition.completedIdx + 1}" },
                            revealedAnswer = transition.completedItem.answers.joinToString(" / "),
                            tiktokUsername = streamUser,
                            totalParticipants = transition.processedCount,
                            winners = transition.winners,
                            mode = mode
                        )
                    },
                    markCompleted = { version ->
                        repository.updateQueueItem(
                            itemId = version.id,
                            status = QueueItemStatus.COMPLETED,
                            expectedInstanceId = version.instanceId
                        )
                    },
                    markNextActive = { version ->
                        repository.updateQueueItem(
                            itemId = version.id,
                            status = QueueItemStatus.ACTIVE,
                            expectedInstanceId = version.instanceId
                        )
                    },
                    onRoundSaved = {
                        _liveState.update { it.copy(lastRoundSavedAtMs = System.currentTimeMillis()) }
                    }
                )
            } finally {
                _liveState.update { it.copy(isSavingRound = false) }
            }
        }

        _messages.tryEmit("تم حفظ السؤال والانتقال إلى (${transition.nextIdx + 1} من ${list.size})")
    }

    private data class CompletedRoundTransition(
        val completedItem: QueueItem,
        val completedVersion: QuestionVersion,
        val completedIdx: Int,
        val winners: List<MatchedWinner>,
        val processedCount: Int,
        val nextIdx: Int,
        val nextVersion: QuestionVersion
    )

    fun selectQueueIndex(index: Int) {
        val list = currentQueueItems()
        if (index !in list.indices) return
        val item = list[index]
        val smartArabic = currentProfile().smartArabicMatch
        synchronized(roundTransitionLock) {
            val instanceId = item.itemInstanceId.trim()
            if (
                item.id == _liveState.value.activeQueueItemId &&
                instanceId == (_liveState.value.activeQueueItemInstanceId?.trim() ?: "")
            ) {
                // Selecting the exact already-active question version must not wipe its winners or counters
                _liveState.update { it.copy(activeQueueIndex = index) }
                return
            }
            activeRoundGeneration = matchEngine.startRound(
                itemId = item.id,
                itemInstanceId = instanceId,
                rawAnswers = item.answers,
                smartArabicMatch = smartArabic
            )
            _liveState.update {
                it.copy(
                    activeQueueItemId = item.id,
                    activeQueueItemInstanceId = instanceId,
                    activeQueueIndex = index,
                    roundStarted = it.roundRunning,
                    answerVisibility = AnswerVisibilityState.MASKED,
                    winners = emptyList(),
                    processedCommentsCount = 0,
                    commentsPerSecond = 0
                )
            }
        }
    }

    fun setWinnerDisplayMode(mode: WinnerDisplayMode) {
        securePrefs.setWinnerDisplayMode(mode)
        _liveState.update { it.copy(winnerDisplayMode = mode) }
    }

    fun saveStreamBrand(name: String, logoPath: String?) {
        val cleanName = ArabicNormalizer.sanitizeDisplayText(name, 36)
        securePrefs.setStreamBrandName(cleanName)
        if (logoPath != null) {
            securePrefs.setStreamLogoPath(logoPath)
        }
        _liveState.update { current ->
            current.copy(
                streamBrandName = cleanName,
                streamLogoPath = logoPath ?: current.streamLogoPath
            )
        }
        _messages.tryEmit("تم تحديث واجهة البث")
    }

    fun addBulkQueueAnswers(rawInput: String, replaceExisting: Boolean) {
        val parsed = BulkQueueParser.parseBulkEntries(rawInput, maxItems = 40)
        if (parsed.isEmpty()) {
            _messages.tryEmit("اكتب كلمة واحدة على الأقل (افصل بسطر جديد أو فاصلة)")
            return
        }
        val smart = currentProfile().smartArabicMatch
        val (preReplaceItemId, preReplaceInstanceId, preReplaceGen) = synchronized(roundTransitionLock) {
            Triple(
                _liveState.value.activeQueueItemId,
                _liveState.value.activeQueueItemInstanceId?.trim() ?: "",
                activeRoundGeneration
            )
        }
        viewModelScope.launch {
            repository.addBulkQueueItems(
                entries = parsed,
                replaceExisting = replaceExisting,
                smartArabic = smart
            ).onSuccess { count ->
                if (replaceExisting) {
                    synchronized(roundTransitionLock) {
                        val currentGenAtSuccess = activeRoundGeneration
                        val currentId = _liveState.value.activeQueueItemId
                        // If snapshot reconciliation already bound a replacement question, do not clear it again;
                        // otherwise clear the pre-replacement round cleanly.
                        if (currentId == null || currentId == preReplaceItemId &&
                            (_liveState.value.activeQueueItemInstanceId?.trim() ?: "") == preReplaceInstanceId &&
                            currentGenAtSuccess == preReplaceGen
                        ) {
                            activeRoundGeneration = matchEngine.clearRound()
                            _liveState.update {
                                it.copy(
                                    activeQueueItemId = null,
                                    activeQueueItemInstanceId = null,
                                    activeQueueIndex = 0,
                                    roundStarted = false,
                                    roundRunning = false,
                                    winners = emptyList(),
                                    processedCommentsCount = 0,
                                    commentsPerSecond = 0
                                )
                            }
                        }
                    }
                }
                _messages.tryEmit("تم توزيع $count إجابة على $count سؤال بنجاح")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر حفظ الإجابات")
            }
        }
    }

    fun addQueueAnswer(promptLabel: String, rawAnswersInput: String) {
        val list = currentQueueItems()
        if (list.size >= 40) {
            _messages.tryEmit("وصل الطابور للحد الأقصى (40 سؤالاً)")
            return
        }
        val answers = rawAnswersInput
            .split(",", "،", "\n", "/")
            .map { ArabicNormalizer.sanitizeDisplayText(it, 60) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        if (answers.isEmpty()) {
            _messages.tryEmit("أدخل إجابة واحدة على الأقل (افصل بينها بفاصلة)")
            return
        }
        // Pick lowest unused slot within 0..39 to avoid colliding orderIndex after deletions
        val usedIndices = list.map { it.orderIndex.toInt() }.toSet()
        val safeOrder = (0..39).firstOrNull { it !in usedIndices } ?: list.size.coerceIn(0, 39)
        val smart = currentProfile().smartArabicMatch

        viewModelScope.launch {
            repository.addQueueItem(
                orderIndex = safeOrder,
                promptLabel = ArabicNormalizer.sanitizeDisplayText(promptLabel, 80).ifBlank { "السؤال ${list.size + 1}" },
                answers = answers,
                smartArabic = smart
            ).onSuccess {
                _messages.tryEmit("أُضيف السؤال (${list.size + 1} من 40)")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر حفظ السؤال")
            }
        }
    }

    fun updateQueueAnswer(item: QueueItem, promptLabel: String, rawAnswersInput: String) {
        val answers = rawAnswersInput
            .split(",", "،", "\n", "/")
            .map { ArabicNormalizer.sanitizeDisplayText(it, 60) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        if (answers.isEmpty()) {
            _messages.tryEmit("أدخل إجابة واحدة على الأقل")
            return
        }
        val smart = currentProfile().smartArabicMatch
        synchronized(roundTransitionLock) {
            if (
                _liveState.value.activeQueueItemId == item.id &&
                (_liveState.value.activeQueueItemInstanceId?.trim() ?: "") == item.itemInstanceId.trim()
            ) {
                activeRoundGeneration = matchEngine.startRound(
                    itemId = item.id,
                    itemInstanceId = item.itemInstanceId.trim(),
                    rawAnswers = answers,
                    smartArabicMatch = smart
                )
                _liveState.update {
                    it.copy(
                        roundStarted = it.roundRunning,
                        winners = emptyList(),
                        processedCommentsCount = 0,
                        commentsPerSecond = 0
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.updateQueueItem(
                itemId = item.id,
                promptLabel = ArabicNormalizer.sanitizeDisplayText(promptLabel, 80).ifBlank { item.promptLabel },
                answers = answers,
                smartArabic = smart
            ).onSuccess {
                _messages.tryEmit("تم تحديث الإجابة بأمان")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "فشل تحديث الإجابة")
            }
        }
    }

    fun moveQueueItem(item: QueueItem, moveUp: Boolean) {
        val list = currentQueueItems()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx == -1) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in list.indices) return
        viewModelScope.launch {
            repository.swapQueueOrder(
                first = list[idx],
                second = list[targetIdx],
                firstNewIndex = targetIdx.coerceIn(0, 39),
                secondNewIndex = idx.coerceIn(0, 39)
            )
        }
    }

    fun deleteQueueItem(item: QueueItem) {
        viewModelScope.launch {
            repository.deleteQueueItem(item.id)
                .onSuccess { _messages.tryEmit("تم حذف الإجابة من الطابور") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذّر الحذف") }
        }
    }

    fun deleteRoundHistory(roundId: String) {
        viewModelScope.launch {
            repository.deleteRound(roundId)
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذّر حذف الجولة") }
        }
    }

    fun updateToggleSetting(key: String, value: Boolean) {
        viewModelScope.launch {
            repository.updateProfileSettings(mapOf(key to value))
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذّر حفظ الإعداد") }
        }
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        securePrefs.setScreenPrivacyEnabled(enabled)
        _liveState.update { it.copy(screenPrivacyEnabled = enabled) }
        _messages.tryEmit(
            if (enabled) "تم تفعيل حماية الشاشة ضد التصوير واللقطات"
            else "تم إيقاف حماية الشاشة"
        )
    }

    fun saveConnectionSettings(
        tiktokUsername: String,
        wssBridgeUrl: String,
        developerTiktokUrl: String,
        bridgeApiKey: String
    ) {
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(tiktokUsername)
        val cleanWss = wssBridgeUrl.trim()
        val normalizedDev = developerTiktokUrl.trim().trimEnd('/')
        val cleanDevUrl = if (normalizedDev.isEmpty() || normalizedDev == "https://www.tiktok.com") {
            UserProfile.DEFAULT_DEV_TIKTOK_URL
        } else {
            developerTiktokUrl.trim()
        }

        if (cleanWss.length > 240) {
            _messages.tryEmit("طول قائمة روابط الخوادم يتجاوز الحد المسموح (240 حرفاً) — اختصر القائمة دون حذف أي جزء تلقائياً")
            return
        }
        if (cleanWss.isNotEmpty()) {
            val tokens = cleanWss.split(",", ";", "\n", " ").map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.any { !ArabicNormalizer.isValidWssUrl(it) }) {
                _messages.tryEmit("يجب أن تبدأ جميع روابط الخوادم بـ wss:// أو اترك الحقل فارغاً للتلقائي")
                return
            }
        }
        if (cleanDevUrl.length > 200) {
            _messages.tryEmit("رابط صفحة تيك توك طويل جداً (الحد الأقصى 200 حرف)")
            return
        }
        if (!ArabicNormalizer.isValidHttpsUrl(cleanDevUrl)) {
            _messages.tryEmit("رابط صفحة تيك توك يجب أن يبدأ بـ https:// فقط")
            return
        }

        securePrefs.saveBridgeApiKey(bridgeApiKey.trim())
        _liveState.update {
            it.copy(
                connectedUsername = cleanUser,
                bridgeApiKeySet = bridgeApiKey.isNotBlank()
            )
        }

        viewModelScope.launch {
            repository.updateProfileSettings(
                mapOf(
                    "tiktokUsername" to cleanUser.take(40),
                    "wssBridgeUrl" to cleanWss,
                    "developerTiktokUrl" to cleanDevUrl
                )
            ).onSuccess {
                _messages.tryEmit("تم حفظ الإعدادات بنجاح")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر حفظ الإعدادات")
            }
        }
    }

    fun loadBridgeApiKey(): String = securePrefs.getBridgeApiKey()

    fun deleteAllUserDataAndSignOut(onReadyToSignOut: () -> Unit) {
        if (_liveState.value.isDeletingAccountData) return
        userRequestedDisconnect = true
        _liveState.update { it.copy(isDeletingAccountData = true) }
        liveGateway.disconnect()
        viewModelScope.launch {
            repository.deleteAllUserData()
                .onSuccess {
                    teardownBeforeSignOut()
                    onReadyToSignOut()
                }
                .onFailure {
                    _liveState.update { state -> state.copy(isDeletingAccountData = false) }
                    _messages.tryEmit("تعذّر حذف البيانات السحابية — تحقّق من الاتصال وأعد المحاولة")
                }
        }
    }

    fun teardownBeforeSignOut() {
        userRequestedDisconnect = true
        liveGateway.disconnect()
        synchronized(roundTransitionLock) {
            activeRoundGeneration = matchEngine.clearRound()
            _liveState.update {
                it.copy(
                    activeQueueItemId = null,
                    activeQueueItemInstanceId = null,
                    roundRunning = false,
                    roundStarted = false,
                    winners = emptyList(),
                    processedCommentsCount = 0,
                    commentsPerSecond = 0
                )
            }
        }
        securePrefs.clearAll()
        commentChannel.close()
    }

    override fun onCleared() {
        super.onCleared()
        userRequestedDisconnect = true
        synchronized(roundTransitionLock) {
            activeRoundGeneration = matchEngine.clearRound()
        }
        commentChannel.close()
        liveGateway.release()
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.handleStreamError(
        error: Throwable,
        fallbackMessage: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val msg = firestoreError?.localizedMessage ?: error.localizedMessage ?: fallbackMessage
        emit(UiState.Error(msg))
    }
}
