package br.com.infoand.browser

import android.os.Bundle
import android.view.View
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.*
import android.text.InputType
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    companion object {
        private const val DEFAULT_HOST = "wequilibriobemestar.sytes.net"
        private const val DEFAULT_PORT = "443"
    }

    private lateinit var address: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private var client = LightpandaCdpClient()
    private val prefs by lazy { getSharedPreferences("infoand_browser", MODE_PRIVATE) }
    private val history = mutableListOf<String>()
    private var historyIndex = -1
    private var activeTab = 0
    private var data = LightpandaCdpClient.PageData("", "", "[]", "")
    private var connected = false
    private var sessionToken = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        address = findViewById(R.id.addressBar)
        output = findViewById(R.id.contentView)
        status = findViewById(R.id.statusView)
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { menu(it) }
        findViewById<ImageButton>(R.id.btnSearch).setOnClickListener { navigate() }
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { back() }
        findViewById<ImageButton>(R.id.btnReload).setOnClickListener { reload() }
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener { home() }
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) { navigate(); true } else false
        }
        findViewById<MaterialButton>(R.id.tabText).setOnClickListener { showTab(0) }
        findViewById<MaterialButton>(R.id.tabHtml).setOnClickListener { showTab(1) }
        findViewById<MaterialButton>(R.id.tabLinks).setOnClickListener { showTab(2) }
        findViewById<MaterialButton>(R.id.tabConsole).setOnClickListener { showTab(3) }

        // Primeira execução: servidor já vem embutido nas configurações do APK.
        if (prefs.getString("host", null).isNullOrBlank()) {
            val legacy = prefs.getString("endpoint", "").orEmpty()
            val parsedHost = legacy.removePrefix("ws://").removePrefix("wss://").substringBefore(":").substringBefore("/")
            val parsedPort = legacy.substringAfterLast(":", DEFAULT_PORT).substringBefore("/")
            val oldHost = parsedHost.ifBlank { DEFAULT_HOST }
            val oldPort = parsedPort.toIntOrNull()?.toString() ?: DEFAULT_PORT
            val migrateOldDirectEndpoint = oldHost == "137.131.202.180" && oldPort == "9222"
            prefs.edit()
                .putString("host", if (migrateOldDirectEndpoint) DEFAULT_HOST else oldHost)
                .putString("port", if (migrateOldDirectEndpoint) DEFAULT_PORT else oldPort)
                .apply()
        }
        status.text = "Aguardando autenticação manual"
        output.text = "InfoAND Browser\n\nAutentique-se para conectar ao servidor e começar a navegar."
    }

    private fun menu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Autenticar / conectar")
            menu.add("Reconectar")
            menu.add("Sobre")
            setOnMenuItemClickListener {
                when (it.title.toString()) {
                    "Autenticar / conectar" -> settings()
                    "Reconectar" -> connect()
                    "Sobre" -> AlertDialog.Builder(this@MainActivity).setTitle("InfoAND Browser")
                        .setMessage("Cliente InfoAND Browser para Lightpanda via CDP. A conexão exige autenticação manual com o token fornecido pelo administrador.")
                        .setPositiveButton("OK", null).show()
                }
                true
            }
            show()
        }
    }

    private fun settings() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 8, 36, 0)
        }
        fun field(label: String, value: String, hintText: String, type: Int): EditText {
            panel.addView(TextView(this).apply { text = label; gravity = Gravity.CENTER_VERTICAL })
            return EditText(this).apply {
                hint = hintText
                inputType = type
                setSingleLine(true)
                setText(value)
                panel.addView(this, LinearLayout.LayoutParams(-1, 48))
            }
        }
        val host = field("Host / IP", prefs.getString("host", DEFAULT_HOST) ?: DEFAULT_HOST,
            "wequilibriobemestar.sytes.net", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val port = field("Porta", prefs.getString("port", DEFAULT_PORT) ?: DEFAULT_PORT,
            DEFAULT_PORT, InputType.TYPE_CLASS_NUMBER)
        val token = field("Token de autenticação (obrigatório)", "",
            "Cole aqui seu token de acesso", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        val dialog = AlertDialog.Builder(this).setTitle("Servidor Lightpanda").setView(panel)
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Restaurar padrão", null)
            .setPositiveButton("Salvar e conectar", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val h = host.text.toString().trim()
                val p = port.text.toString().trim()
                if (h.isBlank()) { host.error = "Informe o host ou IP"; return@setOnClickListener }
                if (p.toIntOrNull() !in 1..65535) { port.error = "Porta inválida"; return@setOnClickListener }
                if (token.text.toString().trim().isBlank()) { token.error = "A autenticação manual é obrigatória"; return@setOnClickListener }
                prefs.edit().putString("host", h).putString("port", p).apply()
                sessionToken = token.text.toString().trim()
                dialog.dismiss()
                connect()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                prefs.edit().putString("host", DEFAULT_HOST).putString("port", DEFAULT_PORT).apply()
                host.setText(DEFAULT_HOST)
                port.setText(DEFAULT_PORT)
                token.setText("")
            }
        }
        dialog.show()
    }

    private fun serverEndpoint(): String {
        val host = prefs.getString("host", DEFAULT_HOST).orEmpty().trim()
        val port = prefs.getString("port", DEFAULT_PORT).orEmpty().trim()
        return "wss://$host:$port/browser-cdp"
    }

    private fun connect() {
        val endpoint = serverEndpoint()
        val token = sessionToken
        if (token.isBlank()) {
            status.text = "Autenticação necessária"
            output.text = "Abra o menu e selecione Autenticar / conectar."
            return
        }
        connected = false
        status.text = "Conectando a ${endpoint.removePrefix("wss://").removePrefix("ws://")}…"
        lifecycleScope.launch {
            try {
                client.close()
                client = LightpandaCdpClient()
                client.connect(endpoint, token)
                connected = true
                status.text = "Conectado a ${endpoint.removePrefix("ws://")}"
                output.text = "Pronto. Digite um endereço ou termo de pesquisa."
            } catch (e: Exception) {
                connected = false
                status.text = "Não foi possível conectar ao servidor"
                output.text = "Falha na conexão automática:\n${e.message}\n\nConfirme se o serviço Lightpanda está acessível no IP e na porta configurados."
            }
        }
    }

    private fun navigate() {
        val input = address.text.toString().trim()
        if (input.isBlank()) return
        if (!connected) { connect(); Toast.makeText(this, "Conectando ao servidor… tente novamente em instantes.", Toast.LENGTH_SHORT).show(); return }
        status.text = "Executando no Lightpanda…"
        lifecycleScope.launch {
            try {
                data = client.navigate(input)
                if (historyIndex < history.lastIndex) while (history.size > historyIndex + 1) history.removeAt(history.lastIndex)
                history.add(input); historyIndex = history.lastIndex
                showTab(activeTab)
                status.text = "Conectado a ${prefs.getString("host", DEFAULT_HOST)}:${prefs.getString("port", DEFAULT_PORT)}"
            } catch (e: Exception) {
                status.text = "Erro ao navegar"
                output.text = "Falha na navegação:\n${e.message}"
            }
        }
    }

    private fun back() {
        if (historyIndex <= 0 || !connected) return
        historyIndex--
        val url = history[historyIndex]
        address.setText(url)
        lifecycleScope.launch {
            try { data = client.navigate(url); showTab(activeTab) }
            catch (e: Exception) { output.text = "Erro ao voltar: ${e.message}" }
        }
    }

    private fun reload() {
        if (!connected) { connect(); return }
        lifecycleScope.launch {
            try { data = client.reload(); showTab(activeTab) }
            catch (e: Exception) { output.text = "Erro ao recarregar: ${e.message}" }
        }
    }

    private fun home() {
        address.setText("")
        activeTab = 0
        output.text = "InfoAND Browser\n\nDigite um endereço ou termo de pesquisa."
    }

    private fun showTab(tab: Int) {
        activeTab = tab
        output.text = when (tab) {
            0 -> data.text.ifBlank { "(Nenhum texto extraído)" }
            1 -> data.html.ifBlank { "(HTML indisponível)" }
            2 -> data.links.ifBlank { "[]" }
            else -> data.console.ifBlank { "(Nenhuma mensagem de console capturada)" }
        }
    }

    override fun onDestroy() {
        client.close()
        super.onDestroy()
    }
}
