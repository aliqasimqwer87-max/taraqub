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
    val activeQueueIndex: Int = 0,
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
        observeQueueClamp()
    }

    private fun observeQueueClamp() {
        viewModelScope.launch {
            queueState.collect { state ->
                if (state is UiState.Success) {
                    val list = state.data
                    _liveState.update { current ->
                        val maxIdx = (list.size - 1).coerceAtLeast(0)
                        if (current.activeQueueIndex > maxIdx) {
                            current.copy(activeQueueIndex = maxIdx, answerVisibility = AnswerVisibilityState.MASKED)
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    /**
     * Ultra-smooth consumer:
     * - Evaluates every comment on Dispatchers.Default in deterministic arrival order
     * - Emits IMMEDIATELY whenever a new winner matches (microsecond-exact rank accuracy)
     * - Throttles non-winner telemetry/counter UI updates to ~10Hz (100ms) so heavy live traffic never lags Compose
     */
    private fun startCommentConsumer() {
        viewModelScope.launch(Dispatchers.Default + consumerErrorHandler) {
            var pendingProcessed = 0
            var lastUiFlushNano = System.nanoTime()
            var windowStartNano = lastUiFlushNano
            var windowComments = 0
            var latestCps = 0
            var pendingUser = ""
            var pendingPreview = ""

            for (comment in commentChannel) {
                val nowNano = System.nanoTime()
                windowComments++
                if (nowNano - windowStartNano >= 1_000_000_000L) {
                    latestCps = windowComments
                    windowComments = 0
                    windowStartNano = nowNano
                }

                val stateSnapshot = _liveState.value
                val winner = if (stateSnapshot.roundRunning && matchEngine.hasActiveTargets()) {
                    matchEngine.processComment(comment)
                } else {
                    null
                }

                if (stateSnapshot.roundRunning) {
                    pendingProcessed++
                }
                pendingUser = comment.displayName.ifBlank { comment.uniqueUsername }
                val isSpoilerHidden = stateSnapshot.answerVisibility == AnswerVisibilityState.MASKED
                pendingPreview = if (winner != null && isSpoilerHidden) {
                    "إجابة صحيحة (مخفية)"
                } else {
                    comment.text.take(40)
                }

                val shouldFlush = winner != null || (nowNano - lastUiFlushNano) >= 100_000_000L
                if (shouldFlush) {
                    val flushCount = pendingProcessed
                    val flushUser = pendingUser
                    val flushPreview = pendingPreview
                    val flushCps = latestCps
                    val winnersSnapshot = if (winner != null) matchEngine.getCurrentWinners() else null
                    val winnerTime = if (winner != null) System.currentTimeMillis() else 0L

                    pendingProcessed = 0
                    lastUiFlushNano = nowNano

                    _liveState.update { current ->
                        current.copy(
                            processedCommentsCount = current.processedCommentsCount + flushCount,
                            commentsPerSecond = flushCps,
                            winners = winnersSnapshot ?: current.winners,
                            latestCommentUser = flushUser,
                            latestCommentPreview = flushPreview,
                            lastWinnerTimestampMs = if (winner != null) winnerTime else current.lastWinnerTimestampMs
                        )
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
        if (list.isEmpty()) return null
        val safeIdx = _liveState.value.activeQueueIndex.coerceIn(0, list.lastIndex)
        return list[safeIdx]
    }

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
        startOrResumeRound()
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

    fun startOrResumeRound() {
        val active = currentActiveItem()
        if (active == null) {
            _messages.tryEmit("أضف إجابة واحدة على الأقل في طابور الـ 40 إجابة أولاً")
            return
        }
        val profile = currentProfile()
        matchEngine.startRound(active.answers, profile.smartArabicMatch)
        _liveState.update {
            it.copy(
                roundRunning = true,
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                commentsPerSecond = 0
            )
        }
        viewModelScope.launch {
            repository.updateQueueItem(active.id, status = QueueItemStatus.ACTIVE)
        }
    }

    fun pauseRound() {
        _liveState.update { it.copy(roundRunning = false, commentsPerSecond = 0) }
    }

    fun resetCurrentRound() {
        val active = currentActiveItem()
        if (active != null) {
            matchEngine.startRound(active.answers, currentProfile().smartArabicMatch)
        } else {
            matchEngine.clearRound()
        }
        _liveState.update {
            it.copy(
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                commentsPerSecond = 0
            )
        }
    }

    fun toggleRevealAnswer() {
        val next = when (_liveState.value.answerVisibility) {
            AnswerVisibilityState.REVEALED -> AnswerVisibilityState.MASKED
            AnswerVisibilityState.MASKED, AnswerVisibilityState.PEEKING -> AnswerVisibilityState.REVEALED
        }
        _liveState.update { it.copy(answerVisibility = next) }

        if (next == AnswerVisibilityState.REVEALED) {
            val active = currentActiveItem() ?: return
            viewModelScope.launch {
                repository.updateQueueItem(active.id, status = QueueItemStatus.REVEALED)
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
        if (_liveState.value.isSavingRound) return
        val list = currentQueueItems()
        if (list.isEmpty()) return
        val safeIdx = _liveState.value.activeQueueIndex.coerceIn(0, list.lastIndex)
        val completedItem = list[safeIdx]
        val winnersSnapshot = matchEngine.getCurrentWinners()
        val processedCount = matchEngine.getTotalCommentsProcessed()
        val mode = _liveState.value.currentMode
        val streamUser = _liveState.value.connectedUsername.ifBlank { currentProfile().tiktokUsername }

        _liveState.update { it.copy(isSavingRound = true) }
        viewModelScope.launch {
            try {
                repository.updateQueueItem(completedItem.id, status = QueueItemStatus.COMPLETED)
                repository.saveCompletedRound(
                    promptLabel = completedItem.promptLabel.ifBlank { "السؤال ${safeIdx + 1}" },
                    revealedAnswer = completedItem.answers.joinToString(" / "),
                    tiktokUsername = streamUser,
                    totalParticipants = processedCount,
                    winners = winnersSnapshot,
                    mode = mode
                ).onSuccess {
                    _liveState.update { it.copy(lastRoundSavedAtMs = System.currentTimeMillis()) }
                }
            } finally {
                _liveState.update { it.copy(isSavingRound = false) }
            }
        }

        val nextIdx = if (safeIdx + 1 < list.size) safeIdx + 1 else 0
        val nextItem = list[nextIdx]
        val wasRunning = _liveState.value.roundRunning
        matchEngine.startRound(nextItem.answers, currentProfile().smartArabicMatch)

        _liveState.update {
            it.copy(
                activeQueueIndex = nextIdx,
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                commentsPerSecond = 0,
                roundRunning = wasRunning
            )
        }
        viewModelScope.launch {
            repository.updateQueueItem(nextItem.id, status = QueueItemStatus.ACTIVE)
        }
        _messages.tryEmit("تم حفظ السؤال والانتقال إلى (${nextIdx + 1} من ${list.size})")
    }

    fun selectQueueIndex(index: Int) {
        val list = currentQueueItems()
        if (index !in list.indices) return
        val item = list[index]
        matchEngine.startRound(item.answers, currentProfile().smartArabicMatch)
        _liveState.update {
            it.copy(
                activeQueueIndex = index,
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                commentsPerSecond = 0
            )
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
        viewModelScope.launch {
            repository.addBulkQueueItems(
                entries = parsed,
                replaceExisting = replaceExisting,
                smartArabic = smart
            ).onSuccess { count ->
                if (replaceExisting) {
                    _liveState.update { it.copy(activeQueueIndex = 0, winners = emptyList(), processedCommentsCount = 0) }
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
        val active = currentActiveItem()
        if (active?.id == item.id) {
            matchEngine.startRound(answers, smart)
            _liveState.update { it.copy(winners = emptyList(), processedCommentsCount = 0) }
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

        if (cleanWss.isNotEmpty()) {
            val tokens = cleanWss.split(",", ";", "\n", " ").map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.any { !ArabicNormalizer.isValidWssUrl(it) }) {
                _messages.tryEmit("يجب أن تبدأ جميع روابط الخوادم بـ wss:// أو اترك الحقل فارغاً للتلقائي")
                return
            }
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
                    "wssBridgeUrl" to cleanWss.take(240),
                    "developerTiktokUrl" to cleanDevUrl.take(200)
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
        matchEngine.clearRound()
        securePrefs.clearAll()
        commentChannel.close()
    }

    override fun onCleared() {
        super.onCleared()
        userRequestedDisconnect = true
        liveGateway.disconnect()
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
