package br.com.infoand.browser

import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LightpandaCdpClient : Closeable {
    data class PageData(val text: String, val html: String, val links: String, val console: String)
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(25, TimeUnit.SECONDS).build()
    private val sequence = AtomicInteger()
    private val lock = Any()
    private val pending = mutableMapOf<Int, CompletableDeferred<JSONObject>>()
    private var ws: WebSocket? = null
    private var opened = CompletableDeferred<Unit>()
    private var sessionId: String? = null
    private var loadEvent = CompletableDeferred<Unit>()
    private val consoleBuffer = ArrayDeque<String>()

    suspend fun connect(endpoint: String, token: String = "") = withContext(Dispatchers.IO) {
        close()
        opened = CompletableDeferred()
        var url = endpoint.trim()
        require(url.isNotEmpty()) { "Endpoint WebSocket não informado" }
        if (!url.startsWith("ws://") && !url.startsWith("wss://")) url = "ws://$url"
        if (token.isNotBlank()) url += (if (url.contains("?")) "&" else "?") + "token=" + URLEncoder.encode(token, "UTF-8")
        ws = http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { opened.complete(Unit) }
            override fun onMessage(webSocket: WebSocket, text: String) = receive(text)
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!opened.isCompleted) opened.completeExceptionally(t)
                rejectAll(t)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                rejectAll(IllegalStateException("WebSocket fechado: $reason"))
            }
        })
        withTimeout(15_000) { opened.await() }
        val created = send("Target.createTarget", JSONObject().put("url", "about:blank"))
        val targetId = created.optString("targetId")
        check(targetId.isNotBlank()) { "Target.createTarget não retornou targetId" }
        val attached = send("Target.attachToTarget", JSONObject().put("targetId", targetId).put("flatten", true))
        sessionId = attached.optString("sessionId").takeIf { it.isNotBlank() }
            ?: error("Target.attachToTarget não retornou sessionId")
        send("Page.enable", JSONObject(), sessionId)
        send("Runtime.enable", JSONObject(), sessionId)
    }

    suspend fun navigate(input: String): PageData {
        val sid = sessionId ?: error("Não conectado ao Lightpanda")
        loadEvent = CompletableDeferred()
        send("Page.navigate", JSONObject().put("url", normalizeUrl(input)), sid)
        try { withTimeout(25_000) { loadEvent.await() } } catch (_: TimeoutCancellationException) { }
        return extract()
    }
    suspend fun reload(): PageData {
        val sid = sessionId ?: error("Não conectado ao Lightpanda")
        loadEvent = CompletableDeferred()
        send("Page.reload", JSONObject().put("ignoreCache", true), sid)
        try { withTimeout(20_000) { loadEvent.await() } } catch (_: TimeoutCancellationException) { }
        return extract()
    }
    suspend fun extract(): PageData {
        val sid = sessionId ?: error("Não conectado ao Lightpanda")
        val text = evaluate("document.body ? document.body.innerText : ''", sid)
        val html = evaluate("document.documentElement ? document.documentElement.outerHTML : ''", sid)
        val links = evaluate("Array.from(document.querySelectorAll('a[href]')).map(a=>({text:(a.innerText||a.textContent||'').trim(),href:a.href}))", sid)
        return PageData(text, html, links, synchronized(consoleBuffer) { consoleBuffer.joinToString("\n") })
    }
    suspend fun evaluate(expression: String, sid: String? = sessionId): String {
        val result = send("Runtime.evaluate", JSONObject().put("expression", expression)
            .put("returnByValue", true).put("awaitPromise", true).put("userGesture", true), sid)
        result.optJSONObject("exceptionDetails")?.let {
            throw IllegalStateException(it.optJSONObject("exception")?.optString("description") ?: it.optString("text"))
        }
        val remote = result.optJSONObject("result") ?: return ""
        val value = remote.opt("value")
        return when (value) {
            null, JSONObject.NULL -> remote.optString("description", "")
            is String -> value
            is JSONObject, is JSONArray -> value.toString()
            else -> value.toString()
        }
    }
    private suspend fun send(method: String, params: JSONObject = JSONObject(), sid: String? = null): JSONObject {
        val id = sequence.incrementAndGet()
        val answer = CompletableDeferred<JSONObject>()
        synchronized(lock) { pending[id] = answer }
        val msg = JSONObject().put("id", id).put("method", method).put("params", params)
        if (!sid.isNullOrBlank()) msg.put("sessionId", sid)
        if (ws?.send(msg.toString()) != true) {
            synchronized(lock) { pending.remove(id) }
            error("Não foi possível enviar comando CDP")
        }
        return try { withTimeout(30_000) { answer.await() } }
        finally { synchronized(lock) { pending.remove(id) } }
    }
    private fun receive(raw: String) {
        try {
            val msg = JSONObject(raw)
            if (msg.has("id")) {
                val id = msg.optInt("id")
                val waiter = synchronized(lock) { pending[id] }
                if (waiter != null && !waiter.isCompleted) {
                    if (msg.has("error")) waiter.completeExceptionally(
                        IllegalStateException(msg.optJSONObject("error")?.optString("message") ?: "Erro CDP"))
                    else waiter.complete(msg.optJSONObject("result") ?: JSONObject())
                }
                return
            }
            when (msg.optString("method")) {
                "Page.loadEventFired", "Page.domContentEventFired" ->
                    if (!loadEvent.isCompleted) loadEvent.complete(Unit)
                "Runtime.consoleAPICalled" -> {
                    val p = msg.optJSONObject("params")
                    val args = p?.optJSONArray("args") ?: JSONArray()
                    val line = (0 until args.length()).joinToString(" ") { i ->
                        val a = args.optJSONObject(i)
                        a?.optString("value", a.optString("description", "")) ?: ""
                    }
                    synchronized(consoleBuffer) {
                        consoleBuffer.addLast("[${p?.optString("type") ?: "log"}] $line")
                        while (consoleBuffer.size > 300) consoleBuffer.removeFirst()
                    }
                }
            }
        } catch (_: Exception) { }
    }
    private fun normalizeUrl(raw: String): String {
        val s = raw.trim()
        require(s.isNotEmpty()) { "Digite um endereço ou pesquisa" }
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return s
        if (s.contains(".") && !s.contains(" ")) return "https://$s"
        return "https://www.google.com/search?q=" + URLEncoder.encode(s, "UTF-8")
    }
    private fun rejectAll(t: Throwable) {
        val list = synchronized(lock) { pending.values.toList().also { pending.clear() } }
        list.forEach { if (!it.isCompleted) it.completeExceptionally(t) }
    }
    override fun close() {
        ws?.close(1000, "client closing")
        ws = null
        sessionId = null
        rejectAll(IllegalStateException("Cliente CDP encerrado"))
    }
}
