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
    private lateinit var address: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private var client = LightpandaCdpClient()
    private val prefs by lazy { getSharedPreferences("infoand_browser", MODE_PRIVATE) }
    private val history = mutableListOf<String>()
    private var historyIndex = -1
    private var activeTab = 0
    private var data = LightpandaCdpClient.PageData("", "", "[]", "")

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
        val ep = prefs.getString("endpoint", "").orEmpty()
        val token = prefs.getString("token", "").orEmpty()
        status.text = if (token.isBlank()) "Token de sessão não configurado" else "Token de sessão configurado"
        if (ep.isNotBlank()) connect()
    }
    private fun menu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Configurar servidor Lightpanda")
            menu.add("Reconectar")
            menu.add("Sobre")
            setOnMenuItemClickListener {
                when (it.title.toString()) {
                    "Configurar servidor Lightpanda" -> settings()
                    "Reconectar" -> connect()
                    "Sobre" -> AlertDialog.Builder(this@MainActivity).setTitle("InfoAND Browser")
                        .setMessage("Cliente headless para Lightpanda via CDP. Sem WebView e sem renderização de pixels.")
                        .setPositiveButton("OK", null).show()
                }
                true
            }
            show()
        }
    }
    private fun settings() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(36, 8, 36, 0) }
        val endpoint = EditText(this).apply {
            hint = "ws://host:9222/ ou wss://dominio/"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString("endpoint", ""))
        }
        val token = EditText(this).apply {
            hint = "Token (opcional)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("token", ""))
        }
        panel.addView(TextView(this).apply { text = "Host / WebSocket"; gravity = Gravity.CENTER_VERTICAL })
        panel.addView(endpoint, LinearLayout.LayoutParams(-1, 52))
        panel.addView(TextView(this).apply { text = "Token de sessão"; gravity = Gravity.CENTER_VERTICAL })
        panel.addView(token, LinearLayout.LayoutParams(-1, 52))
        val dialog = AlertDialog.Builder(this).setTitle("Servidor Lightpanda").setView(panel)
            .setNegativeButton("Cancelar", null).setNeutralButton("Limpar", null)
            .setPositiveButton("Salvar e conectar", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (endpoint.text.isNullOrBlank()) { endpoint.error = "Informe o endpoint"; return@setOnClickListener }
                prefs.edit().putString("endpoint", endpoint.text.toString().trim())
                    .putString("token", token.text.toString().trim()).apply()
                dialog.dismiss()
                connect()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                prefs.edit().remove("endpoint").remove("token").apply()
                client.close()
                status.text = "Token de sessão não configurado"
                output.text = "Configure o servidor Lightpanda no menu."
                dialog.dismiss()
            }
        }
        dialog.show()
    }
    private fun connect() {
        val endpoint = prefs.getString("endpoint", "").orEmpty()
        val token = prefs.getString("token", "").orEmpty()
        if (endpoint.isBlank()) { status.text = "Token de sessão não configurado"; return }
        status.text = "Conectando ao servidor Lightpanda…"
        lifecycleScope.launch {
            try {
                client.close()
                client = LightpandaCdpClient()
                client.connect(endpoint, token)
                status.text = if (token.isBlank()) "Conectado ao servidor Lightpanda • sem token"
                    else "Conectado ao servidor Lightpanda"
                output.text = "CDP conectado. Digite um endereço ou pesquisa."
            } catch (e: Exception) {
                status.text = "Falha na conexão Lightpanda"
                output.text = "Falha ao conectar:\n${e.message}\n\nVerifique WSS/WS, host, porta e acesso externo."
            }
        }
    }
    private fun navigate() {
        val input = address.text.toString().trim()
        if (input.isBlank()) return
        status.text = "Navegando no Lightpanda…"
        lifecycleScope.launch {
            try {
                data = client.navigate(input)
                if (historyIndex < history.lastIndex) while (history.size > historyIndex + 1) history.removeAt(history.lastIndex)
                history.add(input); historyIndex = history.lastIndex
                showTab(activeTab)
                status.text = "Conectado ao servidor Lightpanda"
            } catch (e: Exception) {
                status.text = "Erro ao navegar"
                output.text = "Falha na navegação:\n${e.message}"
            }
        }
    }
    private fun back() {
        if (historyIndex <= 0) return
        historyIndex--
        val url = history[historyIndex]
        address.setText(url)
        lifecycleScope.launch {
            try { data = client.navigate(url); showTab(activeTab) }
            catch (e: Exception) { output.text = "Erro ao voltar: ${e.message}" }
        }
    }
    private fun reload() {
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
