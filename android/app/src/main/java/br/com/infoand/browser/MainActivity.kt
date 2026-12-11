package br.com.infoand.browser

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private data class Favorite(val title: String, val url: String)

    private lateinit var address: EditText
    private lateinit var page: ImageView
    private lateinit var status: TextView
    private lateinit var api: ChromiumApiClient
    private var refreshJob: Job? = null
    private var currentUrl = "about:blank"
    private var currentTitle = "Nova guia"
    private var screenshotWidth = 1280
    private var screenshotHeight = 800
    private val favorites = mutableListOf<Favorite>()
    private val history = mutableListOf<String>()
    private val tabs = mutableListOf<String?>()
    private var selectedTab = 0
    private var operationRunning = false
    private var privateMode = false
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var lastBitmap: Bitmap? = null
    private val captureMutex = Mutex()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        address = findViewById(R.id.addressBar)
        page = findViewById(R.id.pageView)
        status = findViewById(R.id.statusView)
        api = ChromiumApiClient("https://wequilibriobemestar.sytes.net/browser-api")
        loadSavedData()
        tabs.add(null)
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { showMenu() }
        findViewById<ImageButton>(R.id.btnSearch).setOnClickListener { navigate() }
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { runBrowserAction("back") }
        findViewById<ImageButton>(R.id.btnReload).setOnClickListener { reload() }
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener { home() }
        findViewById<ImageButton>(R.id.btnPrivate).setOnClickListener { togglePrivateMode() }
        address.setOnEditorActionListener { _, _, _ -> navigate(); true }
        page.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    if (kotlin.math.abs(event.y - downY) > 8 || kotlin.math.abs(event.x - downX) > 8) moved = true
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val x = toPageX(event.x)
                    val y = toPageY(event.y)
                    val dx = (downX - event.x) * 2.2f
                    val dy = (downY - event.y) * 2.2f
                    safeLaunch {
                        if (moved) api.scroll(x, y, dx.toInt(), dy.toInt()) else api.click(x, y)
                        delay(300)
                        capture()
                    }
                    true
                }
                else -> true
            }
        }
        showHome()
        openExternalIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openExternalIntent(intent)
    }

    private fun openExternalIntent(source: Intent?) {
        val sharedText = if (source?.action == Intent.ACTION_SEND) {
            source.getStringExtra(Intent.EXTRA_TEXT)
        } else null
        val incoming = source?.dataString ?: sharedText
        if (!incoming.isNullOrBlank()) {
            address.setText(incoming.trim())
            navigate()
        }
    }

    private fun safeLaunch(block: suspend () -> Unit) {
        lifecycleScope.launch {
            try { block() }
            catch (e: Exception) { if (!isFinishing && !isDestroyed) showError(e) }
        }
    }

    private fun toPageX(x: Float): Int = (x / page.width.coerceAtLeast(1) * screenshotWidth).toInt().coerceIn(0, screenshotWidth - 1)
    private fun toPageY(y: Float): Int = (y / page.height.coerceAtLeast(1) * screenshotHeight).toInt().coerceIn(0, screenshotHeight - 1)

    private fun normalize(input: String): String {
        val s = input.trim()
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return s
        return if (s.contains(".") && !s.contains(" ")) "https://$s"
        else "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8")
    }

    private fun navigate() {
        if (operationRunning) return
        val raw = address.text?.toString()?.trim().orEmpty()
        if (raw.isBlank()) return
        val target = normalize(raw)
        operationRunning = true
        status.text = "Abrindo página…"
        safeLaunch {
            try {
                api.navigate(target)
                currentUrl = target
                currentTitle = target
                if (!privateMode) {
                    tabs[selectedTab] = target
                    if (history.lastOrNull() != target) history.add(target)
                    saveHistory()
                }
                capture()
                startRefresh()
            } finally { operationRunning = false }
        }
    }

    private fun startRefresh() {
        refreshJob?.cancel()
        refreshJob = lifecycleScope.launch {
            while (isActive) {
                delay(2500)
                try { capture() } catch (_: Exception) { /* mantém a última imagem exibida */ }
            }
        }
    }

    private suspend fun capture() = captureMutex.withLock {
        val bytes = api.screenshot()
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: error("O servidor não retornou uma imagem PNG válida")
        if (isFinishing || isDestroyed) {
            bitmap.recycle()
            return@withLock
        }
        screenshotWidth = bitmap.width.coerceAtLeast(1)
        screenshotHeight = bitmap.height.coerceAtLeast(1)

        // Detach the old drawable before recycling its bitmap. This avoids
        // Canvas drawing a bitmap that was recycled during a refresh.
        val previous = lastBitmap
        page.setImageDrawable(null)
        lastBitmap = bitmap
        page.setImageBitmap(bitmap)
        if (previous != null && previous !== bitmap && !previous.isRecycled) previous.recycle()

        val state = api.state()
        if (state != null) {
            if (state.first.isNotBlank()) currentUrl = state.first
            if (state.second.isNotBlank()) currentTitle = state.second
            if (currentUrl != "about:blank") address.setText(currentUrl)
            if (!privateMode && tabs.isNotEmpty()) tabs[selectedTab] = currentUrl
        }
        status.text = if (privateMode) "Modo privado • sessão temporária" else "Conectado • navegador remoto"
    }

    private fun showError(e: Throwable) {
        status.text = "Não foi possível concluir a ação"
        val message = e.message?.take(220) ?: "Erro de conexão com o navegador remoto."
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }

    private fun togglePrivateMode() {
        if (operationRunning) return
        operationRunning = true
        status.text = if (privateMode) "Encerrando sessão privada…" else "Abrindo sessão privada…"
        safeLaunch {
            try {
                val result = api.setPrivateMode(!privateMode)
                privateMode = result.optBoolean("private", !privateMode)
                currentUrl = result.optString("url", "about:blank")
                currentTitle = if (privateMode) "Navegação privada" else currentUrl
                findViewById<ImageButton>(R.id.btnPrivate).apply {
                    setImageResource(if (privateMode) android.R.drawable.ic_lock_lock else android.R.drawable.ic_menu_view)
                    contentDescription = if (privateMode) "Sair do modo privado" else "Ativar modo privado"
                }
                if (!privateMode && tabs.isNotEmpty()) tabs[selectedTab] = currentUrl.takeIf { it != "about:blank" }
                address.setText(if (currentUrl == "about:blank") "" else currentUrl)
                if (currentUrl == "about:blank") showHome() else {
                    capture()
                    startRefresh()
                }
                status.text = if (privateMode) "Modo privado ativo • não salva histórico" else "Modo normal • histórico habilitado"
            } finally {
                operationRunning = false
            }
        }
    }

    private fun runBrowserAction(action: String) {
        safeLaunch { api.action(action); delay(350); capture() }
    }

    private fun reload() {
        if (currentUrl == "about:blank") return
        runBrowserAction("reload")
    }

    private fun home() {
        refreshJob?.cancel()
        currentUrl = "about:blank"
        currentTitle = "Nova guia"
        if (tabs.isNotEmpty()) tabs[selectedTab] = null
        showHome()
    }

    private fun showHome() {
        address.setText("")
        page.setImageDrawable(null)
        lastBitmap?.let { if (!it.isRecycled) it.recycle() }
        lastBitmap = null
        page.setBackgroundColor(Color.WHITE)
        status.text = "InfoAND Browser"
    }

    private fun newTab() {
        tabs.add(null)
        selectedTab = tabs.lastIndex
        home()
        Toast.makeText(applicationContext, "Nova guia", Toast.LENGTH_SHORT).show()
    }

    private fun showTabs() {
        val labels = tabs.mapIndexed { i, url -> "Guia ${i + 1} • ${url ?: "Nova guia"}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Guias abertas")
            .setItems(labels) { _, which ->
                selectedTab = which
                val url = tabs[which]
                if (url.isNullOrBlank()) home() else {
                    address.setText(url)
                    navigate()
                }
            }
            .setPositiveButton("Nova guia") { _, _ -> newTab() }
            .setNegativeButton("Fechar", null).show()
    }

    private fun showMenu() {
        val items = arrayOf(
            "Nova guia", "Guias abertas", "Favoritos", "Adicionar aos favoritos",
            "Histórico", "Compartilhar página", "Recarregar", "Limpar histórico", "Sobre"
        )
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
        if (privateMode) {
            Toast.makeText(applicationContext, "Favoritos não são salvos durante a navegação privada.", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentUrl == "about:blank" || currentUrl.isBlank()) {
            Toast.makeText(applicationContext, "Abra uma página antes de adicionar aos favoritos.", Toast.LENGTH_SHORT).show()
            return
        }
        val existing = favorites.indexOfFirst { it.url == currentUrl }
        val item = Favorite(currentTitle.ifBlank { currentUrl }, currentUrl)
        if (existing >= 0) favorites[existing] = item else favorites.add(item)
        saveFavorites()
        Toast.makeText(applicationContext, "Adicionado aos favoritos", Toast.LENGTH_SHORT).show()
    }

    private fun showFavorites() {
        if (favorites.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Favoritos").setMessage("Nenhum favorito salvo.")
                .setPositiveButton("OK", null).show()
            return
        }
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 8, 20, 8) }
        val dialog = AlertDialog.Builder(this).setTitle("Favoritos").setView(ScrollView(this).apply { addView(container) })
            .setNegativeButton("Fechar", null).create()
        favorites.toList().forEach { item ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val open = TextView(this).apply {
                text = "${item.title}\n${item.url}"
                textSize = 14f
                setTextColor(Color.rgb(30, 45, 60))
                setPadding(8, 14, 8, 14)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { dialog.dismiss(); address.setText(item.url); navigate() }
            }
            val remove = TextView(this).apply {
                text = "✕"
                textSize = 22f
                setTextColor(Color.RED)
                setPadding(18, 12, 12, 12)
                setOnClickListener {
                    favorites.removeAll { it.url == item.url }
                    saveFavorites()
                    dialog.dismiss()
                    showFavorites()
                }
            }
            row.addView(open); row.addView(remove); container.addView(row)
            val line = View(this).apply { setBackgroundColor(Color.LTGRAY) }
            container.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        }
        dialog.show()
    }

    private fun showHistory() {
        if (privateMode) {
            Toast.makeText(applicationContext, "O histórico fica indisponível no modo privado.", Toast.LENGTH_SHORT).show()
            return
        }
        val values = history.asReversed().distinct()
        if (values.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Histórico").setMessage("Nenhuma página visitada.")
                .setPositiveButton("OK", null).show()
        } else {
            AlertDialog.Builder(this).setTitle("Histórico").setItems(values.toTypedArray()) { _, index ->
                address.setText(values[index]); navigate()
            }.setNegativeButton("Fechar", null).show()
        }
    }

    private fun clearHistory() {
        history.clear()
        saveHistory()
        Toast.makeText(applicationContext, "Histórico limpo", Toast.LENGTH_SHORT).show()
    }

    private fun sharePage() {
        if (currentUrl == "about:blank") {
            Toast.makeText(applicationContext, "Não há página aberta para compartilhar.", Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, currentUrl)
        startActivity(Intent.createChooser(send, "Compartilhar página"))
    }

    private fun showAbout() {
        AlertDialog.Builder(this).setTitle("InfoAND Browser")
            .setMessage("Versão 1.01\nNavegador InfoAND com motor Chromium remoto.")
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

    override fun onDestroy() {
        refreshJob?.cancel()
        page.setImageDrawable(null)
        lastBitmap?.let { if (!it.isRecycled) it.recycle() }
        lastBitmap = null
        super.onDestroy()
    }
}
