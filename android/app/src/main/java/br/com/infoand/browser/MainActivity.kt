package br.com.infoand.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.KeyEvent
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {
    private data class PageEntry(val title: String, val url: String)

    private lateinit var webView: WebView
    private lateinit var address: EditText
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("infoand_browser", Context.MODE_PRIVATE) }
    private val favorites = mutableListOf<PageEntry>()
    private val history = mutableListOf<PageEntry>()
    private val tabs = mutableListOf<String>()
    private var currentTab = 0
    private var customHome = ""
    private var desktopMode = false

    private val homeUrl: String
        get() = customHome.ifBlank { DEFAULT_HOME }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val brandTitle = SpannableString("InfoAND Browser")
        brandTitle.setSpan(
            ForegroundColorSpan(android.graphics.Color.rgb(245, 166, 35)),
            "InfoAND ".length, brandTitle.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        findViewById<TextView>(R.id.browserTitle).text = brandTitle

        address = findViewById(R.id.addressBar)
        webView = findViewById(R.id.browserWebView)
        progress = findViewById(R.id.pageProgress)
        status = findViewById(R.id.statusView)

        loadSavedData()
        configureWebView()
        configureToolbar()
        tabs.add(homeUrl)
        openUrl(intent?.dataString ?: homeUrl)
    }

    private fun configureWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = true
            if (android.os.Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
            userAgentString = WebSettings.getDefaultUserAgent(this@MainActivity)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return routeUrl(request.url.toString())
            }

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = routeUrl(url)

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                progress.visibility = View.VISIBLE
                address.setText(if (url == homeUrl) "" else url)
                status.text = "Carregando página…"
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = View.GONE
                if (url != homeUrl && url.startsWith("http")) {
                    address.setText(url)
                    addHistory(view.title.orEmpty(), url)
                    if (tabs.isNotEmpty()) tabs[currentTab] = url
                } else if (url == homeUrl) {
                    address.setText("")
                }
                status.text = view.title?.takeIf { it.isNotBlank() } ?: "InfoAND Browser"
                updateNavigationButtons()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    progress.visibility = View.GONE
                    status.text = "Falha ao carregar a página"
                }
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                handler.cancel()
                showNotice("Conexão segura recusada: certificado inválido.", Toast.LENGTH_LONG)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                if (!title.isNullOrBlank()) status.text = title
            }
        }

        webView.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimeType)
                    .addRequestHeader("User-Agent", userAgent)
                    .setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType))
                    .setDescription("Download pelo InfoAND Browser")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(url, contentDisposition, mimeType))
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                showNotice("Download iniciado", Toast.LENGTH_SHORT)
            } catch (e: Exception) {
                showNotice("Não foi possível iniciar o download: ${e.message}", Toast.LENGTH_LONG)
            }
        })
    }

    private fun configureToolbar() {
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { if (webView.canGoBack()) webView.goBack() }
        findViewById<ImageButton>(R.id.btnForward).setOnClickListener { if (webView.canGoForward()) webView.goForward() }
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener { goHome() }
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { showMainMenu(it) }
        findViewById<ImageButton>(R.id.btnSearch).setOnClickListener { navigateFromAddress() }
        address.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                navigateFromAddress()
                true
            } else false
        }
    }

    private fun routeUrl(raw: String): Boolean {
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return true
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "http" || scheme == "https") return false
        if (scheme == "about" || scheme == "javascript" || scheme == "data" || scheme == "file") return true
        return try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: Exception) {
            showNotice("Não há aplicativo para abrir este link.", Toast.LENGTH_SHORT)
            true
        }
    }

    private fun normalizeInput(input: String): String {
        val value = input.trim()
        if (value.isEmpty()) return homeUrl
        if (value.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:.*"))) return value
        val looksLikeHost = !value.contains(" ") &&
            (value.equals("localhost", true) || value.startsWith("www.", true) ||
                value.matches(Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:[0-9]+)?(/.*)?$")))
        return if (looksLikeHost) "https://$value"
        else "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8")
    }

    private fun navigateFromAddress() {
        val target = normalizeInput(address.text?.toString().orEmpty())
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(address.windowToken, 0)
        address.clearFocus()
        openUrl(target)
    }

    private fun openUrl(url: String) {
        if (url.isBlank() || url == "about:blank") {
            goHome()
            return
        }
        webView.loadUrl(url)
        if (tabs.isNotEmpty()) tabs[currentTab] = url
    }

    private fun goHome() {
        address.setText("")
        webView.loadUrl(homeUrl)
    }

    private fun updateNavigationButtons() {
        findViewById<ImageButton>(R.id.btnBack).isEnabled = webView.canGoBack()
        findViewById<ImageButton>(R.id.btnForward).isEnabled = webView.canGoForward()
    }

    private fun showMainMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        val entries = listOf(
            "Nova guia", "Guias abertas", "Página inicial", "Definir página inicial",
            "Favoritos", "Adicionar aos favoritos", "Histórico", "Downloads",
            "Recarregar", "Compartilhar página", "Modo computador", "Configurações", "Sobre"
        )
        entries.forEachIndexed { index, label -> popup.menu.add(0, index, index, label) }
        popup.setOnMenuItemClickListener { item -> handleMenu(item.itemId); true }
        popup.show()
    }

    private fun handleMenu(id: Int) {
        when (id) {
            0 -> newTab()
            1 -> showTabs()
            2 -> goHome()
            3 -> editHomePage()
            4 -> showPageList("Favoritos", favorites)
            5 -> addFavorite()
            6 -> showPageList("Histórico", history.asReversed())
            7 -> openDownloads()
            8 -> webView.reload()
            9 -> shareCurrentPage()
            10 -> toggleDesktopMode()
            11 -> showSettings()
            12 -> showAbout()
        }
    }

    private fun editHomePage() {
        val field = EditText(this).apply {
            setSingleLine(true)
            hint = "https://exemplo.com"
            setText(customHome)
            setSelection(text.length)
        }
        AlertDialog.Builder(this).setTitle("Página inicial")
            .setMessage("Informe o endereço que será aberto ao tocar em Início ou Nova guia.")
            .setView(field)
            .setPositiveButton("Salvar") { _, _ ->
                val value = field.text.toString().trim()
                customHome = if (value.isBlank()) "" else normalizeInput(value)
                prefs.edit().putString("homepage", customHome).apply()
                showNotice(if (customHome.isBlank()) "Página inicial padrão restaurada" else "Página inicial salva", Toast.LENGTH_SHORT)
            }
            .setNeutralButton("Restaurar padrão") { _, _ ->
                customHome = ""
                prefs.edit().remove("homepage").apply()
                showNotice("Página inicial padrão restaurada", Toast.LENGTH_SHORT)
            }
            .setNegativeButton("Cancelar", null).show()
    }


    @Suppress("DEPRECATION")
    private fun showNotice(message: CharSequence, duration: Int = Toast.LENGTH_SHORT) {
        val label = TextView(applicationContext).apply {
            text = message
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.rgb(21, 34, 56))
            setPadding(24, 14, 24, 14)
        }
        Toast(applicationContext).apply {
            this.duration = duration
            view = label
        }.show()
    }

    private fun addFavorite() {
        val url = webView.url ?: return
        if (!url.startsWith("http")) return
        val entry = PageEntry(webView.title.orEmpty().ifBlank { url }, url)
        favorites.removeAll { it.url == url }
        favorites.add(0, entry)
        saveEntries("favorites", favorites)
        showNotice("Adicionado aos favoritos", Toast.LENGTH_SHORT)
    }

    private fun showPageList(title: String, pages: List<PageEntry>) {
        if (pages.isEmpty()) {
            AlertDialog.Builder(this).setTitle(title).setMessage("Nenhum item salvo.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = pages.map { "${it.title}\n${it.url}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle(title).setItems(labels) { _, which ->
            openUrl(pages[which].url)
        }.setNeutralButton("Gerenciar") { _, _ ->
            val selected = pages.toTypedArray()
            AlertDialog.Builder(this).setTitle("Remover item")
                .setItems(selected.map { it.title }.toTypedArray()) { _, index ->
                    val item = selected[index]
                    if (title == "Favoritos") {
                        favorites.removeAll { it.url == item.url }
                        saveEntries("favorites", favorites)
                    } else {
                        history.removeAll { it.url == item.url }
                        saveEntries("history", history)
                    }
                    showNotice("Item removido", Toast.LENGTH_SHORT)
                }.setNegativeButton("Fechar", null).show()
        }.setNegativeButton("Fechar", null).show()
    }

    private fun showTabs() {
        val labels = tabs.mapIndexed { index, url ->
            "Guia ${index + 1} • ${if (url.isBlank()) "Nova guia" else url}"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Guias abertas")
            .setItems(labels) { _, which ->
                currentTab = which
                if (tabs[which].isBlank()) goHome() else openUrl(tabs[which])
            }
            .setPositiveButton("Nova guia") { _, _ -> newTab() }
            .setNegativeButton("Fechar guia atual") { _, _ -> closeCurrentTab() }
            .show()
    }

    private fun newTab() {
        tabs.add(homeUrl)
        currentTab = tabs.lastIndex
        goHome()
    }

    private fun closeCurrentTab() {
        if (tabs.size <= 1) {
            tabs[0] = homeUrl
            goHome()
            return
        }
        tabs.removeAt(currentTab)
        currentTab = (currentTab - 1).coerceAtLeast(0)
        openUrl(tabs[currentTab])
    }

    private fun showSettings() {
        val labels = arrayOf(
            "Página inicial: ${if (customHome.isBlank()) "Padrão" else customHome}",
            "Limpar histórico",
            "Limpar cache e cookies",
            "Restaurar zoom padrão"
        )
        AlertDialog.Builder(this).setTitle("Configurações")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> editHomePage()
                    1 -> confirmClearHistory()
                    2 -> confirmClearData()
                    3 -> { webView.settings.textZoom = 100; webView.settings.setSupportZoom(true); showNotice("Zoom restaurado", Toast.LENGTH_SHORT) }
                }
            }.setNegativeButton("Fechar", null).show()
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(this).setTitle("Limpar histórico?")
            .setMessage("Esta ação remove as páginas registradas no histórico.")
            .setPositiveButton("Limpar") { _, _ -> history.clear(); saveEntries("history", history) }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun confirmClearData() {
        AlertDialog.Builder(this).setTitle("Limpar dados de navegação?")
            .setMessage("Remove cache, cookies e dados locais dos sites.")
            .setPositiveButton("Limpar") { _, _ ->
                webView.clearCache(true)
                webView.clearHistory()
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                webView.clearFormData()
                showNotice("Dados de navegação limpos", Toast.LENGTH_SHORT)
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        webView.settings.userAgentString = if (desktopMode) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        } else WebSettings.getDefaultUserAgent(this)
        webView.settings.useWideViewPort = desktopMode
        webView.settings.loadWithOverviewMode = desktopMode
        webView.reload()
        showNotice(if (desktopMode) "Modo computador ativado" else "Modo celular ativado", Toast.LENGTH_SHORT)
    }

    private fun openDownloads() {
        try { startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        catch (_: Exception) { showNotice("Gerenciador de downloads indisponível", Toast.LENGTH_SHORT) }
    }

    private fun shareCurrentPage() {
        val url = webView.url ?: return
        if (!url.startsWith("http")) return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        startActivity(Intent.createChooser(send, "Compartilhar página"))
    }

    private fun showAbout() {
        AlertDialog.Builder(this).setTitle("InfoAND Browser")
            .setMessage("Navegador InfoAND\nRenderização pelo WebView do Android. O provedor ativo é definido nas Opções do desenvolvedor do sistema.")
            .setPositiveButton("OK", null).show()
    }

    private fun addHistory(title: String, url: String) {
        if (!url.startsWith("http")) return
        history.removeAll { it.url == url }
        history.add(0, PageEntry(title.ifBlank { url }, url))
        if (history.size > 500) history.removeAt(history.lastIndex)
        saveEntries("history", history)
    }

    private fun loadSavedData() {
        customHome = prefs.getString("homepage", "").orEmpty()
        loadEntries("favorites", favorites)
        loadEntries("history", history)
    }

    private fun loadEntries(key: String, target: MutableList<PageEntry>) {
        runCatching {
            val array = JSONArray(prefs.getString(key, "[]"))
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                target.add(PageEntry(item.optString("title"), item.optString("url")))
            }
        }
    }

    private fun saveEntries(key: String, entries: List<PageEntry>) {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("title", it.title).put("url", it.url)) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else goHome()
    }

    override fun onDestroy() {
        webView.stopLoading()
        webView.webChromeClient = null
        webView.webViewClient = WebViewClient()
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val DEFAULT_HOME = "https://www.google.com/"
    }
}
