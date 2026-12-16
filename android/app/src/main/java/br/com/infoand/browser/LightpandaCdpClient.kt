package br.com.infoand.browser

import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.Closeable
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LightpandaCdpClient : Closeable {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
    private val sequence = AtomicInteger()
    private val lock = Any()
    private val pending = mutableMapOf<Int, CompletableDeferred<JSONObject>>()
    private var socket: WebSocket? = null
    private var opened = CompletableDeferred<Unit>()
    private var sessionId: String? = null
    private var loadEvent = CompletableDeferred<Unit>()
    @Volatile private var lastFailure: Throwable? = null

    suspend fun connect(endpoint: String) = withContext(Dispatchers.IO) {
        close()
        opened = CompletableDeferred()
        val request = Request.Builder().url(endpoint.trim()).build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(Unit)
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                receive(text)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                lastFailure = t
                if (!opened.isCompleted) opened.completeExceptionally(t)
                rejectAll(t)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                rejectAll(IllegalStateException("Conexão Lightpanda encerrada: $reason"))
            }
        })
        withTimeout(15_000) { opened.await() }
        val created = send("Target.createTarget", JSONObject().put("url", "about:blank"))
        val targetId = created.optString("targetId")
        check(targetId.isNotBlank()) { "Lightpanda não retornou targetId" }
        val attached = send("Target.attachToTarget",
            JSONObject().put("targetId", targetId).put("flatten", true))
        sessionId = attached.optString("sessionId").takeIf { it.isNotBlank() }
            ?: error("Lightpanda não retornou sessionId")
        send("Page.enable", JSONObject(), sessionId)
        send("Runtime.enable", JSONObject(), sessionId)
        send("Emulation.setDeviceMetricsOverride",
            JSONObject().put("width", 800).put("height", 1080)
                .put("deviceScaleFactor", 1).put("mobile", true), sessionId)
    }

    suspend fun navigate(url: String) {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        loadEvent = CompletableDeferred()
        send("Page.navigate", JSONObject().put("url", normalizeUrl(url)), sid)
        try { withTimeout(25_000) { loadEvent.await() } }
        catch (_: TimeoutCancellationException) { }
    }

    suspend fun documentHtml(): String {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        val result = send("Runtime.evaluate",
            JSONObject().put("expression", "document.documentElement.outerHTML")
                .put("returnByValue", true).put("awaitPromise", true), sid)
        val value = result.optJSONObject("result")?.optString("value")
        check(!value.isNullOrBlank()) { "Lightpanda não retornou o HTML da página" }
        return value
    }

    suspend fun screenshot(): ByteArray {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        val result = send("Page.captureScreenshot",
            JSONObject().put("format", "png").put("fromSurface", true)
                .put("captureBeyondViewport", false), sid)
        val data = result.optString("data")
        check(data.isNotBlank()) { "Lightpanda não retornou imagem" }
        return Base64.decode(data, Base64.DEFAULT)
    }

    suspend fun click(x: Int, y: Int) {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        send("Input.dispatchMouseEvent", JSONObject().put("type", "mousePressed")
            .put("x", x).put("y", y).put("button", "left").put("clickCount", 1), sid)
        send("Input.dispatchMouseEvent", JSONObject().put("type", "mouseReleased")
            .put("x", x).put("y", y).put("button", "left").put("clickCount", 1), sid)
    }

    suspend fun scroll(x: Int, y: Int, deltaY: Int) {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        send("Input.dispatchMouseEvent", JSONObject().put("type", "mouseWheel")
            .put("x", x).put("y", y).put("deltaX", 0).put("deltaY", deltaY), sid)
    }

    suspend fun back() {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        val history = send("Page.getNavigationHistory", JSONObject(), sid)
        val index = history.optInt("currentIndex", 0)
        val entries = history.optJSONArray("entries") ?: return
        if (index > 0) {
            val entryId = entries.optJSONObject(index - 1)?.optInt("id") ?: return
            send("Page.navigateToHistoryEntry", JSONObject().put("entryId", entryId), sid)
        }
    }

    suspend fun reload() {
        val sid = sessionId ?: error("Lightpanda não está conectado")
        send("Page.reload", JSONObject().put("ignoreCache", true), sid)
    }

    private suspend fun send(method: String, params: JSONObject = JSONObject(), sid: String? = null): JSONObject {
        val id = sequence.incrementAndGet()
        val answer = CompletableDeferred<JSONObject>()
        synchronized(lock) { pending[id] = answer }
        val message = JSONObject().put("id", id).put("method", method).put("params", params)
        if (!sid.isNullOrBlank()) message.put("sessionId", sid)
        if (socket?.send(message.toString()) != true) {
            synchronized(lock) { pending.remove(id) }
            throw IllegalStateException(lastFailure?.message ?: "Falha ao enviar comando CDP")
        }
        return try { withTimeout(30_000) { answer.await() } }
        finally { synchronized(lock) { pending.remove(id) } }
    }

    private fun receive(raw: String) {
        try {
            val message = JSONObject(raw)
            if (message.has("id")) {
                val id = message.optInt("id")
                val waiter = synchronized(lock) { pending[id] }
                if (waiter != null && !waiter.isCompleted) {
                    if (message.has("error")) {
                        waiter.completeExceptionally(IllegalStateException(
                            message.optJSONObject("error")?.optString("message") ?: "Erro CDP Lightpanda"))
                    } else waiter.complete(message.optJSONObject("result") ?: JSONObject())
                }
                return
            }
            when (message.optString("method")) {
                "Page.loadEventFired", "Page.domContentEventFired" ->
                    if (!loadEvent.isCompleted) loadEvent.complete(Unit)
            }
        } catch (_: Exception) { }
    }

    private fun normalizeUrl(raw: String): String {
        val value = raw.trim()
        require(value.isNotEmpty()) { "Digite um endereço ou pesquisa" }
        if (value.startsWith("http://", true) || value.startsWith("https://", true)) return value
        if (value.contains(".") && !value.contains(" ")) return "https://$value"
        return "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8")
    }

    private fun rejectAll(error: Throwable) {
        val waiters = synchronized(lock) { pending.values.toList().also { pending.clear() } }
        waiters.forEach { if (!it.isCompleted) it.completeExceptionally(error) }
    }

    override fun close() {
        socket?.close(1000, "InfoAND Browser disconnect")
        socket = null
        sessionId = null
        rejectAll(IllegalStateException("Cliente Lightpanda desconectado"))
    }
}
