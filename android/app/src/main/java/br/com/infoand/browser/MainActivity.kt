package br.com.infoand.browser

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var address: EditText
    private lateinit var page: ImageView
    private lateinit var status: TextView
    private lateinit var api: ChromiumApiClient
    private var refreshJob: Job? = null
    private var currentUrl = "about:blank"
    private var desktopMode = false
    private val favorites = linkedSetOf<String>()
    private val history = mutableListOf<String>()
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        address = findViewById(R.id.addressBar)
        page = findViewById(R.id.pageView)
        status = findViewById(R.id.statusView)
        api = ChromiumApiClient("https://wequilibriobemestar.sytes.net")
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { showMenu(it) }
        findViewById<ImageButton>(R.id.btnSearch).setOnClickListener { navigate() }
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { back() }
        findViewById<ImageButton>(R.id.btnReload).setOnClickListener { reload() }
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener { home() }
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
                    if (moved) {
                        val dy = (downY - event.y) * 2.2f
                        val dx = (downX - event.x) * 2.2f
                        lifecycleScope.launch { runCatching { api.scroll(x, y, dx.toInt(), dy.toInt()); capture() } }
                    } else {
                        lifecycleScope.launch { runCatching { api.click(x, y); delay(250); capture() } }
                    }
                    true
                }
                else -> true
            }
        }
        status.text = "InfoAND Browser • Chromium remoto"
        page.setImageResource(android.R.drawable.ic_menu_view)
    }

    private fun toPageX(x: Float): Int = (x / page.width.coerceAtLeast(1) * 1280f).toInt().coerceIn(0, 1280)
    private fun toPageY(y: Float): Int = (y / page.height.coerceAtLeast(1) * 800f).toInt().coerceIn(0, 800)

    private fun normalize(input: String): String {
        val s = input.trim()
        if (s.startsWith("http://", true) || s.startsWith("https://", true)) return s
        return if (s.contains(".") && !s.contains(" ")) "https://$s"
        else "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8")
    }

    private fun navigate() {
        val raw = address.text.toString().trim()
        if (raw.isBlank()) return
        val target = normalize(raw)
        status.text = "Abrindo página…"
        lifecycleScope.launch {
            try {
                api.navigate(target)
                currentUrl = target
                address.setText(target)
                history.add(target)
                capture()
                startRefresh()
            } catch (e: Exception) { showError(e) }
        }
    }

    private fun startRefresh() {
        refreshJob?.cancel()
        refreshJob = lifecycleScope.launch {
            while (isActive) { delay(1800); runCatching { capture() } }
        }
    }

    private suspend fun capture() {
        val bytes = api.screenshot()
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: error("O servidor não retornou uma imagem PNG válida")
        page.setImageBitmap(bitmap)
        api.state()?.let {
            currentUrl = it.first.ifBlank { currentUrl }
            if (currentUrl != "about:blank") address.setText(currentUrl)
        }
        status.text = "Conectado • Chromium"
    }

    private fun showError(e: Throwable) {
        status.text = "Falha ao carregar"
        Toast.makeText(this, e.message ?: "Erro de conexão", Toast.LENGTH_LONG).show()
    }

    private fun back() {
        lifecycleScope.launch {
            try { api.action("back"); delay(350); capture() } catch (e: Exception) { showError(e) }
        }
    }

    private fun reload() {
        lifecycleScope.launch {
            try { api.action("reload"); delay(500); capture() } catch (e: Exception) { showError(e) }
        }
    }

    private fun home() {
        address.setText("")
        page.setImageResource(android.R.drawable.ic_menu_view)
        status.text = "InfoAND Browser"
    }

    private fun showMenu(anchor: View) {
        val items = arrayOf(
            "Nova guia", "Favoritos", "Adicionar aos favoritos", "Histórico",
            "Compartilhar página", "Versão para computador", "Recarregar", "Limpar histórico", "Sobre"
        )
        AlertDialog.Builder(this).setItems(items) { _, which ->
            when (which) {
                0 -> home()
                1 -> showList("Favoritos", favorites.toList())
                2 -> { if (currentUrl != "about:blank") favorites.add(currentUrl); Toast.makeText(this, "Favorito salvo", Toast.LENGTH_SHORT).show() }
                3 -> showList("Histórico", history.reversed())
                4 -> {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, currentUrl)
                    startActivity(Intent.createChooser(send, "Compartilhar página"))
                }
                5 -> lifecycleScope.launch {
                    desktopMode = !desktopMode
                    runCatching { api.setDesktopMode(desktopMode); capture() }.onFailure { showError(it) }
                    Toast.makeText(this@MainActivity, if (desktopMode) "Modo computador ativado" else "Modo móvel ativado", Toast.LENGTH_SHORT).show()
                }
                6 -> reload()
                7 -> { history.clear(); Toast.makeText(this, "Histórico limpo", Toast.LENGTH_SHORT).show() }
                8 -> AlertDialog.Builder(this).setTitle("InfoAND Browser")
                    .setMessage("Navegador InfoAND com motor Chromium remoto.").setPositiveButton("OK", null).show()
            }
        }.show()
    }

    private fun showList(title: String, values: List<String>) {
        if (values.isEmpty()) {
            AlertDialog.Builder(this).setTitle(title).setMessage("Nenhum item salvo.")
                .setPositiveButton("OK", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle(title).setItems(values.toTypedArray()) { _, index ->
            address.setText(values[index]); navigate()
        }.setNegativeButton("Fechar", null).show()
    }

    override fun onDestroy() {
        refreshJob?.cancel()
        super.onDestroy()
    }
}
