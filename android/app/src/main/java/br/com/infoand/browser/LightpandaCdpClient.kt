package br.com.infoand.browser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ChromiumApiClient(base: String) {
    private val baseUrl = base.trimEnd('/')
    private val apiToken = BuildConfig.INFOAND_BROWSER_API_TOKEN
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            if (apiToken.isBlank()) error("Token mestre não foi configurado na compilação do aplicativo.")
            val builder = Request.Builder().url(baseUrl + path)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $apiToken")
            if (method == "POST") builder.post((body ?: JSONObject()).toString().toRequestBody(jsonType))
            else builder.get()
            http.newCall(builder.build()).execute().use { response ->
                val content = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val reason = runCatching { JSONObject(content).optString("error") }.getOrDefault("")
                    throw IllegalStateException(when (response.code) {
                        401 -> "Servidor recusou a sessão do aplicativo (401)."
                        404 -> "Rota da API do navegador não encontrada (404)."
                        else -> "Servidor HTTP ${response.code}: ${reason.ifBlank { content.take(180) }}"
                    })
                }
                content
            }
        }

    suspend fun navigate(url: String) {
        val result = JSONObject(request("/api/browser/navigate", "POST", JSONObject().put("url", url)))
        if (!result.optBoolean("ok")) error(result.optString("error", "Falha ao navegar"))
    }

    suspend fun screenshot(): ByteArray {
        val result = JSONObject(request("/api/browser/screenshot"))
        val encoded = result.optString("data")
        if (encoded.isBlank()) error("Screenshot vazio")
        return android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
    }

    suspend fun state(): Pair<String, String>? {
        val result = JSONObject(request("/api/browser/state"))
        return if (result.optBoolean("ok")) result.optString("url") to result.optString("title") else null
    }

    suspend fun click(x: Int, y: Int) {
        request("/api/browser/click", "POST", JSONObject().put("x", x).put("y", y))
    }

    suspend fun scroll(x: Int, y: Int, dx: Int, dy: Int) {
        request("/api/browser/scroll", "POST", JSONObject()
            .put("x", x).put("y", y).put("deltaX", dx).put("deltaY", dy))
    }

    suspend fun action(name: String) {
        require(name in setOf("back", "reload", "forward"))
        request("/api/browser/$name", "POST", JSONObject())
    }

    suspend fun setPrivateMode(enabled: Boolean): JSONObject {
        val result = JSONObject(request(
            "/api/browser/private", "POST", JSONObject().put("enabled", enabled)
        ))
        if (!result.optBoolean("ok")) error(result.optString("error", "Falha ao alterar modo privado"))
        return result
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        request("/api/browser/desktop", "POST", JSONObject().put("enabled", enabled))
    }
}
