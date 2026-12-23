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
import com.example.data.security.SecurePrefs
import com.example.domain.ArabicNormalizer
import com.example.domain.LiveMatchEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    val latestCommentPreview: String = "",
    val latestCommentUser: String = "",
    val lastRoundSavedAtMs: Long? = null,
    val currentMode: RoundMode = RoundMode.SIMULATION,
    val bridgeApiKeySet: Boolean = false,
    val roundElapsedMs: Long = 0L
)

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
    private val commentChannel = Channel<LiveComment>(capacity = 1024)

    private val _liveState = MutableStateFlow(
        LiveBoardState(
            connectedUsername = ArabicNormalizer.sanitizeTikTokUsername(initialTiktokUsername),
            bridgeApiKeySet = securePrefs.getBridgeApiKey().isNotBlank()
        )
    )
    val liveState: StateFlow<LiveBoardState> = _liveState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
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

    init {
        viewModelScope.launch {
            val result = repository.ensureProfileExists(displayName, email, initialTiktokUsername)
            result.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر تهيئة ملف الحساب")
            }
        }
        startCommentConsumer()
        observeGatewayEvents()
    }

    private fun startCommentConsumer() {
        // Dedicated single-threaded-order consumer on Dispatchers.Default for ultra-low latency
        viewModelScope.launch(Dispatchers.Default) {
            for (comment in commentChannel) {
                val stateSnapshot = _liveState.value
                val winner = if (stateSnapshot.roundRunning && matchEngine.hasActiveTargets()) {
                    matchEngine.processComment(comment)
                } else {
                    null
                }
                val isSpoilerHidden = stateSnapshot.answerVisibility == AnswerVisibilityState.MASKED
                _liveState.update { current ->
                    current.copy(
                        processedCommentsCount = current.processedCommentsCount + 1,
                        winners = if (winner != null) matchEngine.getCurrentWinners() else current.winners,
                        latestCommentUser = comment.displayName.ifBlank { comment.uniqueUsername },
                        latestCommentPreview = if (winner != null && isSpoilerHidden) {
                            "إجابة صحيحة (مخفية)"
                        } else {
                            comment.text.take(40)
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            liveGateway.comments.collect { comment ->
                commentChannel.trySend(comment)
            }
        }
    }

    private fun observeGatewayEvents() {
        viewModelScope.launch {
            liveGateway.statusEvents.collect { event ->
                _liveState.update { state ->
                    when (event) {
                        GatewayEvent.Connecting -> state.copy(
                            connectionStatus = LiveConnectionStatus.CONNECTING,
                            connectionError = null
                        )
                        is GatewayEvent.ConnectedLive -> state.copy(
                            connectionStatus = LiveConnectionStatus.CONNECTED_LIVE,
                            connectedUsername = event.username,
                            currentMode = RoundMode.LIVE,
                            connectionError = null
                        )
                        is GatewayEvent.ConnectedSimulation -> state.copy(
                            connectionStatus = LiveConnectionStatus.CONNECTED_SIMULATION,
                            connectedUsername = event.username,
                            currentMode = RoundMode.SIMULATION,
                            connectionError = null
                        )
                        GatewayEvent.Disconnected -> state.copy(
                            connectionStatus = LiveConnectionStatus.DISCONNECTED,
                            roundRunning = false
                        )
                        is GatewayEvent.Error -> state.copy(
                            connectionStatus = LiveConnectionStatus.ERROR,
                            connectionError = event.message,
                            roundRunning = false
                        )
                    }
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
            _messages.tryEmit("أدخل اسم مستخدم تيك توك صحيح (أحرف وأرقام و _ أو .)")
            return
        }
        val profile = currentProfile()
        val apiKey = securePrefs.getBridgeApiKey()
        _liveState.update { it.copy(connectedUsername = cleanUser, connectionError = null) }
        liveGateway.connectLive(cleanUser, profile.wssBridgeUrl, apiKey)
        viewModelScope.launch {
            repository.updateProfileSettings(mapOf("tiktokUsername" to cleanUser))
        }
    }

    fun startSimulationStream(usernameInput: String) {
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(usernameInput)
            .ifBlank { currentProfile().tiktokUsername.ifBlank { "taraqqub_live" } }
        _liveState.update { it.copy(connectedUsername = cleanUser, connectionError = null) }
        liveGateway.startSimulation(
            username = cleanUser,
            activeAnswersProvider = { currentActiveItem()?.answers.orEmpty() },
            scope = viewModelScope
        )
        startOrResumeRound()
    }

    fun disconnectStream() {
        liveGateway.disconnect()
        _liveState.update { it.copy(roundRunning = false) }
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
                // Always re-mask when starting a round so answers never spoil on live broadcast
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0
            )
        }
        viewModelScope.launch {
            repository.updateQueueItem(active.id, status = QueueItemStatus.ACTIVE)
        }
    }

    fun pauseRound() {
        _liveState.update { it.copy(roundRunning = false) }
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
                processedCommentsCount = 0
            )
        }
    }

    /**
     * Toggle answer visibility explicitly — only the host can reveal answers on stream.
     */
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

    /**
     * Saves the current round asynchronously in background (never blocks live matching)
     * and advances to the next queued answer while strictly resetting visibility to MASKED.
     */
    fun completeRoundAndAdvance() {
        val list = currentQueueItems()
        if (list.isEmpty()) return
        val safeIdx = _liveState.value.activeQueueIndex.coerceIn(0, list.lastIndex)
        val completedItem = list[safeIdx]
        val winnersSnapshot = matchEngine.getCurrentWinners()
        val processedCount = matchEngine.getTotalCommentsProcessed()
        val mode = _liveState.value.currentMode
        val streamUser = _liveState.value.connectedUsername.ifBlank { currentProfile().tiktokUsername }

        // Async persistence so round transitions feel instantaneous
        viewModelScope.launch {
            repository.updateQueueItem(completedItem.id, status = QueueItemStatus.COMPLETED)
            repository.saveCompletedRound(
                promptLabel = completedItem.promptLabel.ifBlank { "الجولة ${safeIdx + 1}" },
                revealedAnswer = completedItem.answers.joinToString(" / "),
                tiktokUsername = streamUser,
                totalParticipants = processedCount,
                winners = winnersSnapshot,
                mode = mode
            ).onSuccess {
                _liveState.update { it.copy(lastRoundSavedAtMs = System.currentTimeMillis()) }
            }
        }

        val nextIdx = if (safeIdx + 1 < list.size) safeIdx + 1 else 0
        val nextItem = list[nextIdx]
        val wasRunning = _liveState.value.roundRunning
        matchEngine.startRound(nextItem.answers, currentProfile().smartArabicMatch)

        _liveState.update {
            it.copy(
                activeQueueIndex = nextIdx,
                // CRITICAL: Always force MASKED on every round transition
                answerVisibility = AnswerVisibilityState.MASKED,
                winners = emptyList(),
                processedCommentsCount = 0,
                roundRunning = wasRunning
            )
        }
        viewModelScope.launch {
            repository.updateQueueItem(nextItem.id, status = QueueItemStatus.ACTIVE)
        }
        _messages.tryEmit("تم حفظ الجولة والانتقال إلى (${nextIdx + 1} / ${list.size}) — الإجابة مخفية")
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
                processedCommentsCount = 0
            )
        }
    }

    fun addQueueAnswer(promptLabel: String, rawAnswersInput: String) {
        val list = currentQueueItems()
        if (list.size >= 40) {
            _messages.tryEmit("وصل الطابور للحد الأقصى (40 إجابة)")
            return
        }
        val answers = rawAnswersInput
            .split(",", "،", "\n", "/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        if (answers.isEmpty()) {
            _messages.tryEmit("أدخل إجابة واحدة على الأقل (افصل بينها بفاصلة)")
            return
        }
        val nextOrder = (list.maxOfOrNull { it.orderIndex }?.toInt() ?: -1) + 1
        val safeOrder = nextOrder.coerceIn(0, 39)
        val smart = currentProfile().smartArabicMatch

        viewModelScope.launch {
            repository.addQueueItem(
                orderIndex = safeOrder,
                promptLabel = promptLabel.ifBlank { "الجولة ${list.size + 1}" },
                answers = answers,
                smartArabic = smart
            ).onSuccess {
                _messages.tryEmit("أُضيفت الإجابة إلى الطابور (${list.size + 1}/40)")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر حفظ الإجابة")
            }
        }
    }

    fun updateQueueAnswer(item: QueueItem, promptLabel: String, rawAnswersInput: String) {
        val answers = rawAnswersInput
            .split(",", "،", "\n", "/")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(10)
        if (answers.isEmpty()) {
            _messages.tryEmit("أدخل إجابة واحدة على الأقل")
            return
        }
        viewModelScope.launch {
            repository.updateQueueItem(
                itemId = item.id,
                promptLabel = promptLabel.ifBlank { item.promptLabel },
                answers = answers,
                smartArabic = currentProfile().smartArabicMatch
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
            repository.swapQueueOrder(list[idx], list[targetIdx])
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

    fun saveConnectionSettings(
        tiktokUsername: String,
        wssBridgeUrl: String,
        developerTiktokUrl: String,
        bridgeApiKey: String
    ) {
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(tiktokUsername)
        val cleanWss = wssBridgeUrl.trim()
        val cleanDevUrl = developerTiktokUrl.trim()

        if (!ArabicNormalizer.isValidWssUrl(cleanWss)) {
            _messages.tryEmit("رابط الخادم الوسيط يجب أن يبدأ بـ wss:// فقط للتشفير")
            return
        }
        if (!ArabicNormalizer.isValidHttpsUrl(cleanDevUrl)) {
            _messages.tryEmit("رابط صفحة تيك توك يجب أن يبدأ بـ https:// فقط")
            return
        }

        // Persist sensitive bridge token exclusively inside Android Keystore encrypted storage
        securePrefs.saveBridgeApiKey(bridgeApiKey)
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
                    "developerTiktokUrl" to cleanDevUrl.ifEmpty { UserProfile.DEFAULT_DEV_TIKTOK_URL }.take(200)
                )
            ).onSuccess {
                _messages.tryEmit("تم حفظ الإعدادات وتشفير المفتاح محلياً بنجاح")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذّر حفظ الإعدادات")
            }
        }
    }

    fun loadBridgeApiKey(): String = securePrefs.getBridgeApiKey()

    fun teardownBeforeSignOut() {
        liveGateway.disconnect()
        commentChannel.close()
    }

    override fun onCleared() {
        super.onCleared()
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
