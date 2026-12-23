package com.example.data.live

import com.example.data.model.LiveComment
import com.example.domain.ArabicNormalizer
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Abstraction over TikTok Live comment ingestion.
 * Supports:
 * 1) Automatic Managed TikTok Live WebSocket (EulerStream wss://ws.eulerstream.com)
 *    with optional custom encrypted wss:// relay override and optional API key.
 * 2) Local High-Speed & Stress-Burst Simulation Mode (explicitly badged in UI).
 */
interface TikTokLiveGateway {
    val comments: SharedFlow<LiveComment>
    val statusEvents: SharedFlow<GatewayEvent>
    fun connectLive(username: String, wssBridgeUrl: String = "", apiKey: String = "")
    fun startSimulation(
        username: String,
        activeAnswersProvider: () -> List<String>,
        scope: CoroutineScope,
        burstMode: Boolean = false
    )
    fun disconnect()
}

sealed interface GatewayEvent {
    data object Connecting : GatewayEvent
    data class ConnectedLive(
        val username: String,
        val usingCustomRelay: Boolean = false,
        val latencyMs: Long = 0L,
        val relayLabel: String = "خادم تلقائي"
    ) : GatewayEvent
    data class ConnectedSimulation(val username: String) : GatewayEvent
    data object Disconnected : GatewayEvent
    data class Error(val message: String) : GatewayEvent
}

/**
 * Pure Kotlin helper for building a deduplicated, TLS-only (wss://) relay candidate list.
 */
object TikTokRelayPool {
    const val EULER_PRIMARY_WSS = "wss://ws.eulerstream.com"
    const val TIKTOOL_SECONDARY_WSS = "wss://api.tik.tools/ws"

    val DEFAULT_BUILT_IN_RELAYS: List<String> = listOf(
        EULER_PRIMARY_WSS,
        TIKTOOL_SECONDARY_WSS
    )

    fun buildCandidates(rawCustomRelays: String): List<String> {
        val customValid = rawCustomRelays
            .split(",", ";", "\n", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() && ArabicNormalizer.isValidWssUrl(it) }
            .distinct()
            .take(5)
        // Always include built-in relays so fastest available encrypted relay wins automatically
        return (customValid + DEFAULT_BUILT_IN_RELAYS).distinct()
    }

    fun friendlyLabelFor(url: String): String = when {
        url.contains("eulerstream", ignoreCase = true) -> "خادم سريع 1"
        url.contains("tik.tools", ignoreCase = true) -> "خادم سريع 2"
        else -> "خادم مخصّص"
    }
}

/**
 * Pure Kotlin parser for TikTok Live WebSocket payloads (testable on JVM/Robolectric).
 * Supports both EulerStream batch JSON (`messages: [...]`) and single-event relay JSON.
 */
object TikTokLiveCommentParser {
    private const val MAX_FRAME_CHARS = 32_768
    private const val MAX_COMMENT_CHARS = 160
    private val ALLOWED_EVENT_TYPES = setOf(
        "chat",
        "comment",
        "webcastchatmessage",
        "message",
        "chatmessage"
    )

    fun parseFrame(
        rawJson: String,
        nextSequence: () -> Long,
        arrivedNano: Long = System.nanoTime(),
        arrivedEpochMs: Long = System.currentTimeMillis()
    ): List<LiveComment> {
        if (rawJson.isBlank() || rawJson.length > MAX_FRAME_CHARS) return emptyList()
        return runCatching {
            val root = JSONObject(rawJson)
            val messagesArray = root.optJSONArray("messages")
            if (messagesArray != null) {
                val results = ArrayList<LiveComment>(messagesArray.length())
                for (i in 0 until messagesArray.length()) {
                    val item = messagesArray.optJSONObject(i) ?: continue
                    parseSingleObject(item, nextSequence, arrivedNano, arrivedEpochMs)?.let {
                        results.add(it)
                    }
                }
                return results
            }
            listOfNotNull(parseSingleObject(root, nextSequence, arrivedNano, arrivedEpochMs))
        }.getOrDefault(emptyList())
    }

    private fun parseSingleObject(
        obj: JSONObject,
        nextSequence: () -> Long,
        arrivedNano: Long,
        arrivedEpochMs: Long
    ): LiveComment? {
        val rawType = obj.optString("event", obj.optString("type", "")).trim().lowercase()
        if (rawType.isNotEmpty() && rawType !in ALLOWED_EVENT_TYPES) return null

        val payload = obj.optJSONObject("data") ?: obj
        val userObj = payload.optJSONObject("user") ?: payload

        val rawComment = payload.optString(
            "comment",
            payload.optString("content", payload.optString("text", ""))
        )
        val commentText = ArabicNormalizer.sanitizeDisplayText(rawComment, MAX_COMMENT_CHARS)
        if (commentText.isEmpty()) return null

        val rawHandle = userObj.optString("uniqueId", userObj.optString("username", "viewer"))
        val handle = ArabicNormalizer.sanitizeDisplayText(rawHandle, 40).ifBlank { "viewer" }
        val rawNickname = userObj.optString("nickname", handle)
        val nickname = ArabicNormalizer.sanitizeDisplayText(rawNickname, 48).ifBlank { handle }
        val userId = ArabicNormalizer.sanitizeDisplayText(
            userObj.optString("userId", userObj.optString("id", handle)),
            64
        ).ifBlank { handle }

        val avatar = extractSafeAvatarUrl(userObj)

        return LiveComment(
            userId = userId,
            uniqueUsername = handle,
            displayName = nickname,
            avatarUrl = avatar,
            text = commentText,
            arrivedNano = arrivedNano,
            arrivedEpochMs = arrivedEpochMs,
            sequenceNumber = nextSequence()
        )
    }

    private fun extractSafeAvatarUrl(userObj: JSONObject): String {
        val direct = userObj.optString(
            "profilePictureUrl",
            userObj.optString("avatarUrl", "")
        )
        if (direct.startsWith("https://") && ArabicNormalizer.isValidHttpsUrl(direct)) {
            return direct
        }
        val nested = userObj.optJSONObject("profilePicture") ?: userObj.optJSONObject("avatarThumb")
        val nestedUrls = nested?.optJSONArray("urls") ?: nested?.optJSONArray("urlList")
        val firstUrl = nestedUrls?.optString(0).orEmpty()
        return if (firstUrl.startsWith("https://") && ArabicNormalizer.isValidHttpsUrl(firstUrl)) {
            firstUrl
        } else {
            ""
        }
    }
}

class DefaultTikTokLiveGateway : TikTokLiveGateway {

    private val sequence = AtomicLong(0L)
    private val raceGeneration = AtomicLong(0L)

    private val _comments = MutableSharedFlow<LiveComment>(
        replay = 0,
        extraBufferCapacity = 2048,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val comments: SharedFlow<LiveComment> = _comments.asSharedFlow()

    private val _statusEvents = MutableSharedFlow<GatewayEvent>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val statusEvents: SharedFlow<GatewayEvent> = _statusEvents.asSharedFlow()

    // Hardened TLS-only client — no plaintext downgrade, no redirects (SSRF mitigation)
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var activeWebSocket: WebSocket? = null
    private val racingSockets = java.util.concurrent.CopyOnWriteArrayList<WebSocket>()
    private var simulationJob: Job? = null

    override fun connectLive(username: String, wssBridgeUrl: String, apiKey: String) {
        disconnect()
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(username)
        if (!ArabicNormalizer.isValidTikTokUsername(cleanUser)) {
            _statusEvents.tryEmit(GatewayEvent.Error("اكتب اسم حساب تيك توك صحيحاً أولاً."))
            return
        }

        val candidates = TikTokRelayPool.buildCandidates(wssBridgeUrl)
        val genId = raceGeneration.incrementAndGet()
        val winnerChosen = java.util.concurrent.atomic.AtomicBoolean(false)
        val failedCount = java.util.concurrent.atomic.AtomicInteger(0)
        val highestPriorityError = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val encodedUser = URLEncoder.encode(cleanUser, "UTF-8")
        val cleanKey = apiKey.trim()
        val startNano = System.nanoTime()

        _statusEvents.tryEmit(GatewayEvent.Connecting)

        for (baseUrl in candidates) {
            val isBuiltIn = baseUrl in TikTokRelayPool.DEFAULT_BUILT_IN_RELAYS
            val separator = if (baseUrl.contains("?")) "&" else "?"
            val finalUrl = buildString {
                append(baseUrl)
                append(separator)
                append("uniqueId=")
                append(encodedUser)
                if (cleanKey.isNotEmpty()) {
                    append("&apiKey=")
                    append(URLEncoder.encode(cleanKey, "UTF-8"))
                }
            }

            val requestBuilder = try {
                Request.Builder().url(finalUrl)
            } catch (_: IllegalArgumentException) {
                if (failedCount.incrementAndGet() == candidates.size && !winnerChosen.get()) {
                    _statusEvents.tryEmit(GatewayEvent.Error("تعذّر تجهيز الاتصال بالبث المباشر."))
                }
                continue
            }

            if (!isBuiltIn && cleanKey.isNotEmpty()) {
                requestBuilder.addHeader("Authorization", "Bearer $cleanKey")
                requestBuilder.addHeader("x-api-key", cleanKey)
            }

            lateinit var candidateSocket: WebSocket
            candidateSocket = okHttpClient.newWebSocket(
                requestBuilder.build(),
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        if (raceGeneration.get() != genId) {
                            webSocket.cancel()
                            return
                        }
                        if (winnerChosen.compareAndSet(false, true)) {
                            activeWebSocket = webSocket
                            val latencyMs = ((System.nanoTime() - startNano) / 1_000_000L).coerceAtLeast(1L)
                            // Immediately cancel slower competing relays
                            for (other in racingSockets) {
                                if (other !== webSocket) {
                                    other.cancel()
                                }
                            }
                            racingSockets.clear()
                            _statusEvents.tryEmit(
                                GatewayEvent.ConnectedLive(
                                    username = cleanUser,
                                    usingCustomRelay = !isBuiltIn,
                                    latencyMs = latencyMs,
                                    relayLabel = TikTokRelayPool.friendlyLabelFor(baseUrl)
                                )
                            )
                        } else {
                            webSocket.cancel()
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (raceGeneration.get() != genId || activeWebSocket !== webSocket) return
                        val parsed = TikTokLiveCommentParser.parseFrame(
                            rawJson = text,
                            nextSequence = { sequence.incrementAndGet() }
                        )
                        for (comment in parsed) {
                            _comments.tryEmit(comment)
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (raceGeneration.get() != genId) return
                        racingSockets.remove(webSocket)

                        if (activeWebSocket === webSocket) {
                            activeWebSocket = null
                            val msg = friendlyErrorForCode(response?.code)
                            _statusEvents.tryEmit(GatewayEvent.Error(msg))
                            return
                        }

                        if (!winnerChosen.get()) {
                            val code = response?.code
                            if (code == 404 || code == 429 || code == 401 || code == 403) {
                                highestPriorityError.compareAndSet(null, friendlyErrorForCode(code))
                            }
                            if (failedCount.incrementAndGet() >= candidates.size) {
                                val safeMsg = highestPriorityError.get()
                                    ?: "تعذّر الوصول لأي خادم بث الآن. تأكّد من الإنترنت وأن الحساب مباشر."
                                _statusEvents.tryEmit(GatewayEvent.Error(safeMsg))
                            }
                        }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (raceGeneration.get() != genId || activeWebSocket !== webSocket) return
                        activeWebSocket = null
                        _statusEvents.tryEmit(GatewayEvent.Disconnected)
                    }
                }
            )
            racingSockets.add(candidateSocket)
        }
    }

    private fun friendlyErrorForCode(code: Int?): String = when (code) {
        401, 403 -> "تعذّر قبول المفتاح — جرّب حذفه للاتصال التلقائي أو التحقق منه في الخيارات المخفية."
        404 -> "البث غير مفتوح حالياً لهذا الحساب — تأكّد من أن الحساب مباشر الآن."
        429 -> "الخوادم مزدحمة الآن — أعد المحاولة بعد قليل."
        else -> "تعذّر الاتصال بالبث الآن. تأكّد من الإنترنت وأن الحساب مباشر."
    }

    override fun startSimulation(
        username: String,
        activeAnswersProvider: () -> List<String>,
        scope: CoroutineScope,
        burstMode: Boolean
    ) {
        disconnect()
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(username).ifBlank { "taraqqub_demo" }
        _statusEvents.tryEmit(GatewayEvent.ConnectedSimulation(cleanUser))

        val errorHandler = CoroutineExceptionHandler { _, _ ->
            _statusEvents.tryEmit(GatewayEvent.Error("توقفت التجربة بشكل غير متوقع."))
        }

        simulationJob = scope.launch(Dispatchers.Default + errorHandler) {
            var tick = 0
            val distractors = listOf("هلا", "منورين", "شلونكم", "سؤال صعب", "كفو", "استمر", "سرعة", "ممكن تلميح", "بغداد", "البصرة")
            while (isActive) {
                if (burstMode) {
                    // Heavy traffic stress test: ~45 comments/sec without stalling UI
                    repeat(5) {
                        tick++
                        emitSimulatedComment(tick, activeAnswersProvider(), distractors, stressId = tick)
                    }
                    delay(110L)
                } else {
                    delay(Random.nextLong(260L, 680L))
                    tick++
                    emitSimulatedComment(tick, activeAnswersProvider(), distractors, stressId = null)
                }
            }
        }
    }

    private fun emitSimulatedComment(
        tick: Int,
        targets: List<String>,
        distractors: List<String>,
        stressId: Int?
    ) {
        val baseViewer = SIM_VIEWERS[Random.nextInt(SIM_VIEWERS.size)]
        val handle = if (stressId != null && tick % 3 == 0) {
            "${baseViewer.handle}_$stressId"
        } else {
            baseViewer.handle
        }
        val displayName = if (stressId != null && tick % 3 == 0) {
            "${baseViewer.name} $stressId"
        } else {
            baseViewer.name
        }

        val commentText = if (targets.isNotEmpty() && tick % (if (stressId != null) 7 else 2) == 0) {
            val chosen = targets[Random.nextInt(targets.size)]
            when (Random.nextInt(4)) {
                0 -> chosen
                1 -> chosen.replace('ة', 'ه').replace('أ', 'ا')
                2 -> "  $chosen!  "
                else -> "الجواب $chosen"
            }
        } else {
            distractors[Random.nextInt(distractors.size)]
        }

        _comments.tryEmit(
            LiveComment(
                userId = "sim_$handle",
                uniqueUsername = handle,
                displayName = displayName,
                avatarUrl = "",
                text = commentText,
                arrivedNano = System.nanoTime(),
                arrivedEpochMs = System.currentTimeMillis(),
                sequenceNumber = sequence.incrementAndGet()
            )
        )
    }

    override fun disconnect() {
        raceGeneration.incrementAndGet()
        simulationJob?.cancel()
        simulationJob = null
        for (socket in racingSockets) {
            socket.cancel()
        }
        racingSockets.clear()
        val ws = activeWebSocket
        activeWebSocket = null
        ws?.close(1000, "User disconnected")
        _statusEvents.tryEmit(GatewayEvent.Disconnected)
    }

    private data class SimViewer(val handle: String, val name: String)

    companion object {
        const val DEFAULT_EULER_WSS_URL = TikTokRelayPool.EULER_PRIMARY_WSS

        private val SIM_VIEWERS = listOf(
            SimViewer("ali_baghdad", "علي البغدادي"),
            SimViewer("noor_basra", "نور البصراوية"),
            SimViewer("zaid_erbil", "زيد الأربيلي"),
            SimViewer("fatima_iq", "فاطمة العراقية"),
            SimViewer("hussein_k", "حسين الكرخي"),
            SimViewer("sara_najaf", "سارة النجفي"),
            SimViewer("mustafa_m", "مصطفى الموصلي"),
            SimViewer("omar_samarra", "عمر السامرائي"),
            SimViewer("zainab_h", "زينب حيدر"),
            SimViewer("youssef_f", "يوسف الفراتي"),
            SimViewer("layla_ar", "ليلى قاسم"),
            SimViewer("hassan_r", "حسن الربيعي")
        )
    }
}

