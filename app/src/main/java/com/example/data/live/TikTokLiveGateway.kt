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
 * 1) Hardened Encrypted WSS Relay Bridge (compatible with TikTokLiveJava / EulerStream WebSocket streams)
 * 2) Local High-Speed & Stress-Burst Simulation Mode (explicitly badged in UI)
 */
interface TikTokLiveGateway {
    val comments: SharedFlow<LiveComment>
    val statusEvents: SharedFlow<GatewayEvent>
    fun connectLive(username: String, wssBridgeUrl: String, apiKey: String)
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
    data class ConnectedLive(val username: String) : GatewayEvent
    data class ConnectedSimulation(val username: String) : GatewayEvent
    data object Disconnected : GatewayEvent
    data class Error(val message: String) : GatewayEvent
}

class DefaultTikTokLiveGateway : TikTokLiveGateway {

    private val sequence = AtomicLong(0L)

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
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var activeWebSocket: WebSocket? = null
    private var simulationJob: Job? = null

    override fun connectLive(username: String, wssBridgeUrl: String, apiKey: String) {
        disconnect()
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(username)
        if (!ArabicNormalizer.isValidTikTokUsername(cleanUser)) {
            _statusEvents.tryEmit(GatewayEvent.Error("اسم مستخدم تيك توك غير صالح"))
            return
        }
        val cleanUrl = wssBridgeUrl.trim()
        if (cleanUrl.isEmpty() || !ArabicNormalizer.isValidWssUrl(cleanUrl)) {
            _statusEvents.tryEmit(
                GatewayEvent.Error("يرجى ضبط رابط خادم وسيط مشفّر (wss://) في الإعدادات مثل EulerStream أو TikTokLiveJava، أو تشغيل وضع التجربة.")
            )
            return
        }

        _statusEvents.tryEmit(GatewayEvent.Connecting)

        val encodedUser = URLEncoder.encode(cleanUser, "UTF-8")
        val separator = if (cleanUrl.contains("?")) "&" else "?"
        val finalUrl = "$cleanUrl${separator}uniqueId=$encodedUser"

        val requestBuilder = try {
            Request.Builder().url(finalUrl)
        } catch (_: IllegalArgumentException) {
            _statusEvents.tryEmit(GatewayEvent.Error("صيغة رابط الخادم غير صالحة"))
            return
        }

        val cleanKey = apiKey.trim()
        if (cleanKey.isNotEmpty()) {
            requestBuilder.addHeader("Authorization", "Bearer $cleanKey")
            requestBuilder.addHeader("x-api-key", cleanKey)
        }

        activeWebSocket = okHttpClient.newWebSocket(
            requestBuilder.build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _statusEvents.tryEmit(GatewayEvent.ConnectedLive(cleanUser))
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text.length > MAX_FRAME_CHARS) return
                    parseIncomingComment(text)?.let { _comments.tryEmit(it) }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    // Never leak raw tokens or full internal URLs in user-facing error messages
                    val safeMessage = when (response?.code) {
                        401, 403 -> "رفض الخادم الوسيط المصادقة (تحقّق من مفتاح API)"
                        404 -> "نقطة البث غير موجودة على الخادم الوسيط"
                        429 -> "تم تجاوز حد الطلبات المؤقت على الخادم — أعد المحاولة بعد لحظات"
                        else -> "تعذّر الاتصال بخادم البث المشفّر"
                    }
                    _statusEvents.tryEmit(GatewayEvent.Error(safeMessage))
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _statusEvents.tryEmit(GatewayEvent.Disconnected)
                }
            }
        )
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
            _statusEvents.tryEmit(GatewayEvent.Error("توقفت المحاكاة بشكل غير متوقع"))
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
        simulationJob?.cancel()
        simulationJob = null
        activeWebSocket?.close(1000, "User disconnected")
        activeWebSocket = null
        _statusEvents.tryEmit(GatewayEvent.Disconnected)
    }

    private fun parseIncomingComment(rawJson: String): LiveComment? {
        return runCatching {
            val root = JSONObject(rawJson)
            val type = root.optString("type", root.optString("event", "chat")).lowercase()
            if (type !in ALLOWED_EVENT_TYPES) return null

            val payload = root.optJSONObject("data") ?: root
            val userObj = payload.optJSONObject("user") ?: payload
            val rawComment = payload.optString("comment", payload.optString("text", ""))
            val commentText = ArabicNormalizer.sanitizeDisplayText(rawComment, MAX_COMMENT_CHARS)
            if (commentText.isEmpty()) return null

            val rawHandle = userObj.optString("uniqueId", userObj.optString("username", "viewer"))
            val handle = ArabicNormalizer.sanitizeDisplayText(rawHandle, 40).ifBlank { "viewer" }
            val rawNickname = userObj.optString("nickname", handle)
            val nickname = ArabicNormalizer.sanitizeDisplayText(rawNickname, 48).ifBlank { handle }
            val userId = ArabicNormalizer.sanitizeDisplayText(
                userObj.optString("userId", handle),
                64
            ).ifBlank { handle }
            val avatar = userObj.optString("profilePictureUrl", userObj.optString("avatarUrl", ""))
                .takeIf { ArabicNormalizer.isValidHttpsUrl(it) && it.startsWith("https://") } ?: ""

            LiveComment(
                userId = userId,
                uniqueUsername = handle,
                displayName = nickname,
                avatarUrl = avatar,
                text = commentText,
                arrivedNano = System.nanoTime(),
                arrivedEpochMs = System.currentTimeMillis(),
                sequenceNumber = sequence.incrementAndGet()
            )
        }.getOrNull()
    }

    private data class SimViewer(val handle: String, val name: String)

    companion object {
        private const val MAX_FRAME_CHARS = 16_384
        private const val MAX_COMMENT_CHARS = 160
        private val ALLOWED_EVENT_TYPES = setOf("chat", "comment", "webcastchatmessage", "message")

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
