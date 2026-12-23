package com.example.data.live

import com.example.data.model.LiveComment
import com.example.domain.ArabicNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
 * 1) Encrypted WSS Relay Bridge (compatible with TikTokLiveJava / EulerStream WebSocket event streams)
 * 2) Local High-Speed Simulation Mode (explicitly badged in UI for testing outside a live stream)
 */
interface TikTokLiveGateway {
    val comments: SharedFlow<LiveComment>
    val statusEvents: SharedFlow<GatewayEvent>
    fun connectLive(username: String, wssBridgeUrl: String, apiKey: String)
    fun startSimulation(username: String, activeAnswersProvider: () -> List<String>, scope: CoroutineScope)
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
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val comments: SharedFlow<LiveComment> = _comments.asSharedFlow()

    private val _statusEvents = MutableSharedFlow<GatewayEvent>(
        replay = 1,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val statusEvents: SharedFlow<GatewayEvent> = _statusEvents.asSharedFlow()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Keep WebSocket alive
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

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

        val requestBuilder = Request.Builder().url(finalUrl)
        if (apiKey.isNotBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
            requestBuilder.addHeader("x-api-key", apiKey.trim())
        }

        activeWebSocket = okHttpClient.newWebSocket(
            requestBuilder.build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _statusEvents.tryEmit(GatewayEvent.ConnectedLive(cleanUser))
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    parseIncomingComment(text)?.let { _comments.tryEmit(it) }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val msg = t.localizedMessage ?: "تعذّر الاتصال بخادم البث"
                    _statusEvents.tryEmit(GatewayEvent.Error(msg))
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
        scope: CoroutineScope
    ) {
        disconnect()
        val cleanUser = ArabicNormalizer.sanitizeTikTokUsername(username).ifBlank { "taraqqub_demo" }
        _statusEvents.tryEmit(GatewayEvent.ConnectedSimulation(cleanUser))

        simulationJob = scope.launch {
            var tick = 0
            val distractors = listOf("هلا", "منور", "كيف الحال", "سؤال صعب", "كفو", "استمر", "سرعة", "ممكن تلميح")
            while (isActive) {
                delay(Random.nextLong(280L, 820L))
                tick++
                val targets = activeAnswersProvider()
                val viewer = SIM_VIEWERS[Random.nextInt(SIM_VIEWERS.size)]
                val commentText = if (targets.isNotEmpty() && tick % 2 == 0) {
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
                        userId = "sim_${viewer.handle}",
                        uniqueUsername = viewer.handle,
                        displayName = viewer.name,
                        avatarUrl = viewer.avatarUrl,
                        text = commentText,
                        arrivedNano = System.nanoTime(),
                        arrivedEpochMs = System.currentTimeMillis(),
                        sequenceNumber = sequence.incrementAndGet()
                    )
                )
            }
        }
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
            if (type !in setOf("chat", "comment", "webcastchatmessage", "message")) return null

            val payload = root.optJSONObject("data") ?: root
            val userObj = payload.optJSONObject("user") ?: payload
            val commentText = payload.optString("comment", payload.optString("text", "")).trim()
            if (commentText.isEmpty()) return null

            val handle = userObj.optString("uniqueId", userObj.optString("username", "viewer"))
            val nickname = userObj.optString("nickname", handle)
            val userId = userObj.optString("userId", handle)
            val avatar = userObj.optString("profilePictureUrl", userObj.optString("avatarUrl", ""))
                .takeIf { it.startsWith("https://") } ?: ""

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

    private data class SimViewer(val handle: String, val name: String, val avatarUrl: String)

    companion object {
        private val SIM_VIEWERS = listOf(
            SimViewer("saud_fast", "سعود الحربي", ""),
            SimViewer("noura_live", "نورة العتيبي", ""),
            SimViewer("ali_iq99", "علي البغدادي", ""),
            SimViewer("fahad_q", "فهد القحطاني", ""),
            SimViewer("reem_star", "ريم الشمري", ""),
            SimViewer("youssef_m", "يوسف المصري", ""),
            SimViewer("layla_ar", "ليلى الأردنية", ""),
            SimViewer("omar_k", "عمر الكويتي", ""),
            SimViewer("zainab_h", "زينب حسين", ""),
            SimViewer("tariq_z", "طارق الزهراني", ""),
            SimViewer("hana_d", "هنا الدوسري", ""),
            SimViewer("khaled_r", "خالد الراشد", "")
        )
    }
}
