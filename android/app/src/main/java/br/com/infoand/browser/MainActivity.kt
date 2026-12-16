package br.com.infoand.browser

import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import android.view.MotionEvent
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    companion object {
        private const val HOME_URL = "https://infoand.sytes.net/"
        // Reverse proxy existente para o CDP Lightpanda (serviço local na porta 9222).
        private const val LIGHTPANDA_CDP = "wss://wequilibriobemestar.sytes.net/browser-cdp"
    }

    private data class Favorite(val title: String, val url: String)

    private lateinit var address: EditText
    private lateinit var page: WebView
    private lateinit var lightpandaView: ImageView
    private lateinit var engineButton: TextView
    private val lightpanda = LightpandaCdpClient()
    private var usingLightpanda = false
    private var lightpandaConnected = false
    private var touchStartX = 0f
    private var touchStartY = 0f
    private lateinit var status: TextView
    private var currentUrl = "about:blank"
    private var currentTitle = "Nova guia"
    private val favorites = mutableListOf<Favorite>()
    private val history = mutableListOf<String>()
    private val tabs = mutableListOf<String?>()
    private var selectedTab = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        address = findViewById(R.id.addressBar)
        page = findViewById(R.id.pageView)
        lightpandaView = findViewById(R.id.lightpandaView)
        engineButton = findViewById(R.id.btnEngine)
        status = findViewById(R.id.statusView)
        configureWebView()
        loadSavedData()
        tabs.add(null)

        engineButton.setOnClickListener { switchEngine() }
        lightpandaView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.x
                    touchStartY = event.y
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val scaleX = 800f / lightpandaView.width.coerceAtLeast(1)
                    val scaleY = 1080f / lightpandaView.height.coerceAtLeast(1)
                    val x = (event.x * scaleX).toInt().coerceIn(0, 799)
                    val y = (event.y * scaleY).toInt().coerceIn(0, 1079)
                    val delta = event.y - touchStartY
                    lifecycleScope.launch {
                        runCatching {
                            if (kotlin.math.abs(delta) > 12f) {
                                lightpanda.scroll(x, y, (-delta * scaleY).toInt())
                            } else {
                                lightpanda.click(x, y)
                            }
                            delay(450)
                            captureLightpanda()
                        }.onFailure { showLightpandaError(it) }
                    }
                    true
                }
                else -> true
            }
        }
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { showMenu() }
        findViewById<ImageButton>(R.id.btnSearch).setOnClickListener { navigate() }
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { goBack() }
        findViewById<ImageButton>(R.id.btnReload).setOnClickListener { reload() }
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener { home() }
        address.setOnEditorActionListener { _, _, _ -> navigate(); true }
        address.setOnClickListener { address.selectAll() }
        address.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) address.post { address.selectAll() }
        }
        showHome()
    }

    @Suppress("SetJavaScriptEnabled")
    private fun configureWebView() {
        page.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = true
            userAgentString = WebSettings.getDefaultUserAgent(this@MainActivity)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(page, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            page.settings.safeBrowsingEnabled = true
        }
        page.webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) currentTitle = title
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                status.text = if (newProgress < 100) "Carregando página • $newProgress%" else "Página carregada"
            }
        }
        page.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") return false
                return openExternal(uri)
            }

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                val uri = Uri.parse(url)
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") return false
                return openExternal(uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    address.setText(url)
                    tabs[selectedTab] = url
                }
                status.text = "Carregando página…"
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    address.setText(url)
                    tabs[selectedTab] = url
                    if (url.startsWith("http")) {
                        if (history.lastOrNull() != url) history.add(url)
                        saveHistory()
                    }
                }
                status.text = "InfoAND Browser • Página real"
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    status.text = "Falha ao carregar página"
                    Toast.makeText(this@MainActivity, error?.description ?: "Erro de navegação", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun openExternal(uri: Uri): Boolean {
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: Exception) {
            Toast.makeText(this, "Não há aplicativo para abrir este endereço.", Toast.LENGTH_SHORT).show()
            true
        }
    }

    private fun normalize(input: String): String {
        val value = input.trim()
        if (value.startsWith("http://", true) || value.startsWith("https://", true)) return value
        return if (value.contains(".") && !value.contains(" ")) "https://$value"
        else "https://www.google.com/search?q=" + java.net.URLEncoder.encode(value, "UTF-8")
    }

    private fun navigate() {
        val raw = address.text?.toString()?.trim().orEmpty()
        if (raw.isBlank()) return
        val target = normalize(raw)
        currentUrl = target
        tabs[selectedTab] = target
        if (usingLightpanda) {
            lifecycleScope.launch {
                try {
                    ensureLightpanda()
                    lightpanda.navigate(target)
                    delay(650)
                    captureLightpanda()
                    status.text = "Lightpanda • página carregada"
                } catch (e: Exception) { showLightpandaError(e) }
            }
        } else page.loadUrl(target)
    }

    private fun goBack() {
        if (usingLightpanda) {
            lifecycleScope.launch {
                runCatching { lightpanda.back(); delay(500); captureLightpanda() }
                    .onFailure { showLightpandaError(it) }
            }
        } else if (page.canGoBack()) page.goBack() else home()
    }

    private fun reload() {
        if (currentUrl == "about:blank") return
        if (usingLightpanda) {
            lifecycleScope.launch {
                runCatching { lightpanda.reload(); delay(650); captureLightpanda() }
                    .onFailure { showLightpandaError(it) }
            }
        } else page.reload()
    }

    private fun home() {
        currentUrl = HOME_URL
        currentTitle = "InfoAND"
        if (tabs.isNotEmpty()) tabs[selectedTab] = HOME_URL
        address.setText(HOME_URL)
        if (usingLightpanda) {
            lifecycleScope.launch {
                try {
                    ensureLightpanda()
                    lightpanda.navigate(HOME_URL)
                    delay(650)
                    captureLightpanda()
                } catch (e: Exception) { showLightpandaError(e) }
            }
        } else page.loadUrl(HOME_URL)
    }

    private fun showHome() {
        home()
    }

    private fun switchEngine() {
        usingLightpanda = !usingLightpanda
        if (usingLightpanda) {
            page.visibility = android.view.View.GONE
            lightpandaView.visibility = android.view.View.VISIBLE
            engineButton.text = "Lightpanda"
            status.text = "Conectando ao Lightpanda…"
            lifecycleScope.launch {
                try {
                    ensureLightpanda()
                    lightpanda.navigate(currentUrl.takeIf { it.startsWith("http") } ?: HOME_URL)
                    delay(650)
                    captureLightpanda()
                    status.text = "Lightpanda • motor ativo"
                } catch (e: Exception) { showLightpandaError(e) }
            }
        } else {
            lightpanda.close()
            lightpandaConnected = false
            lightpandaView.visibility = android.view.View.GONE
            page.visibility = android.view.View.VISIBLE
            engineButton.text = "WebView"
            if (currentUrl.startsWith("http")) page.loadUrl(currentUrl) else page.loadUrl(HOME_URL)
            status.text = "Google WebView • motor ativo"
        }
    }

    private suspend fun ensureLightpanda() {
        if (lightpandaConnected) return
        lightpanda.connect(LIGHTPANDA_CDP)
        lightpandaConnected = true
    }

    private suspend fun captureLightpanda() {
        val bytes = lightpanda.screenshot()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: error("Lightpanda retornou uma imagem inválida")
        lightpandaView.setImageBitmap(bitmap)
        val old = currentUrl
        address.setText(old)
    }

    private fun showLightpandaError(error: Throwable) {
        lightpandaConnected = false
        status.text = "Falha no motor Lightpanda"
        Toast.makeText(this, error.message ?: "Não foi possível conectar ao Lightpanda", Toast.LENGTH_LONG).show()
    }

    private fun newTab() {
        tabs.add(null)
        selectedTab = tabs.lastIndex
        home()
        Toast.makeText(this, "Nova guia", Toast.LENGTH_SHORT).show()
    }

    private fun showTabs() {
        val labels = tabs.mapIndexed { index, url -> "Guia ${index + 1} • ${url ?: "Nova guia"}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Guias abertas")
            .setItems(labels) { _, which ->
                selectedTab = which
                val url = tabs[which]
                if (url.isNullOrBlank()) home() else {
                    currentUrl = url
                    page.loadUrl(url)
                }
            }
            .setPositiveButton("Nova guia") { _, _ -> newTab() }
            .setNegativeButton("Fechar", null).show()
    }

    private fun showMenu() {
        val items = arrayOf("Nova guia", "Guias abertas", "Favoritos", "Adicionar aos favoritos",
            "Histórico", "Compartilhar página", "Recarregar", "Limpar histórico", "Sobre")
        AlertDialog.Builder(this).setItems(items) { _, which ->
            when (which) {
                0 -> newTab()
                1 -> showTabs()
                2 -> showFavorites()
                3 -> addFavorite()
                4 -> showHistory()
                5 -> sharePage()
                6 -> reload()
                7 -> clearHistory()
                8 -> showAbout()
            }
        }.show()
    }

    private fun addFavorite() {
        if (!currentUrl.startsWith("http")) {
            Toast.makeText(this, "Abra uma página antes de favoritar.", Toast.LENGTH_SHORT).show()
            return
        }
        val item = Favorite(currentTitle.ifBlank { currentUrl }, currentUrl)
        val index = favorites.indexOfFirst { it.url == currentUrl }
        if (index >= 0) favorites[index] = item else favorites.add(item)
        saveFavorites()
        Toast.makeText(this, "Adicionado aos favoritos", Toast.LENGTH_SHORT).show()
    }

    private fun showFavorites() {
        if (favorites.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Favoritos").setMessage("Nenhum favorito salvo.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = favorites.map { "${it.title}\n${it.url}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Favoritos").setItems(labels) { _, index ->
            address.setText(favorites[index].url)
            navigate()
        }.setNegativeButton("Fechar", null).show()
    }

    private fun showHistory() {
        val values = history.asReversed().distinct()
        if (values.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Histórico").setMessage("Nenhuma página visitada.")
                .setPositiveButton("OK", null).show()
        } else {
            AlertDialog.Builder(this).setTitle("Histórico").setItems(values.toTypedArray()) { _, index ->
                address.setText(values[index])
                navigate()
            }.setNegativeButton("Fechar", null).show()
        }
    }

    private fun clearHistory() {
        history.clear()
        saveHistory()
        Toast.makeText(this, "Histórico limpo", Toast.LENGTH_SHORT).show()
    }

    private fun sharePage() {
        if (!currentUrl.startsWith("http")) return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, currentUrl)
        startActivity(Intent.createChooser(send, "Compartilhar página"))
    }

    private fun showAbout() {
        AlertDialog.Builder(this).setTitle("InfoAND Browser")
            .setMessage("Navegação com renderização nativa do Android WebView. O serviço Lightpanda permanece independente no servidor.")
            .setPositiveButton("OK", null).show()
    }

    private fun loadSavedData() {
        val prefs = getSharedPreferences("infoand_browser", MODE_PRIVATE)
        runCatching {
            val array = JSONArray(prefs.getString("favorites", "[]"))
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                favorites.add(Favorite(obj.optString("title"), obj.optString("url")))
            }
        }
        runCatching {
            val array = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until array.length()) history.add(array.optString(i))
        }
    }

    private fun saveFavorites() {
        val array = JSONArray()
        favorites.forEach { array.put(JSONObject().put("title", it.title).put("url", it.url)) }
        getSharedPreferences("infoand_browser", MODE_PRIVATE).edit().putString("favorites", array.toString()).apply()
    }

    private fun saveHistory() {
        val array = JSONArray()
        history.takeLast(500).forEach { array.put(it) }
        getSharedPreferences("infoand_browser", MODE_PRIVATE).edit().putString("history", array.toString()).apply()
    }

    override fun onBackPressed() {
        if (usingLightpanda) goBack()
        else if (page.canGoBack()) page.goBack() else super.onBackPressed()
    }

    override fun onPause() {
        page.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        page.onResume()
    }

    override fun onDestroy() {
        (page.parent as? ViewGroup)?.removeView(page)
        page.stopLoading()
        page.webChromeClient = null
        page.webViewClient = WebViewClient()
        page.destroy()
        lightpanda.close()
        super.onDestroy()
    }
}
