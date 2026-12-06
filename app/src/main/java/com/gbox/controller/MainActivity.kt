package com.gbox.controller

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val bg = Color.rgb(8, 8, 12)
    private val panel = Color.rgb(22, 18, 31)
    private val inputBg = Color.rgb(14, 12, 20)
    private val purple = Color.rgb(176, 38, 255)
    private val buttonPurple = Color.rgb(65, 28, 94)
    private val primaryPurple = Color.rgb(122, 26, 184)
    private val dangerBg = Color.rgb(92, 24, 42)

    private lateinit var storage: ControllerStorage
    private lateinit var apiClient: ControllerApiClient
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private var isBusy = false
    private var showToken = false
    private var lastKey = ""

    private lateinit var statusView: TextView
    private lateinit var tokenInput: EditText
    private lateinit var toggleTokenButton: Button
    private lateinit var clearTokenButton: Button
    private lateinit var daysInput: EditText
    private lateinit var maxDevicesInput: EditText
    private lateinit var generateKeyButton: Button
    private lateinit var generatedKeyView: TextView
    private lateinit var copyKeyButton: Button
    private lateinit var refreshNodesButton: Button
    private lateinit var nodesSummaryView: TextView
    private lateinit var nodesContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        storage = ControllerStorage(applicationContext)
        apiClient = ControllerApiClient(applicationContext)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(24))
        }
        scroll.addView(page)

        page.addView(label("GBOX", 32f, purple, true))
        page.addView(label("CONTROLLER", 18f, Color.WHITE, true))

        statusView = label("Pronto. Informe seu x-admin-token para gerenciar o GBOX Cloud.", 14f, Color.LTGRAY, false)
        page.addView(card(statusView))
        page.addView(spacer(12))

        page.addView(label("AUTENTICAÇÃO ADMIN", 18f, Color.WHITE, true))
        tokenInput = inputField("Digite seu x-admin-token", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        tokenInput.setText(storage.getAdminToken())
        page.addView(card(tokenInput))
        page.addView(spacer(6))

        toggleTokenButton = actionButton("Mostrar / Ocultar token", buttonPurple, 44) {
            toggleTokenVisibility()
        }
        page.addView(toggleTokenButton)
        page.addView(spacer(6))

        clearTokenButton = actionButton("Limpar token salvo", dangerBg, 44) {
            storage.clearAdminToken()
            tokenInput.setText("")
            setStatus("Token removido deste aparelho.", Color.LTGRAY)
        }
        page.addView(clearTokenButton)
        page.addView(spacer(14))

        page.addView(label("GERAR KEY PARA DISPOSITIVO", 18f, Color.WHITE, true))
        page.addView(label("Validade em dias (days):", 13f, Color.LTGRAY, false))
        daysInput = inputField("30", InputType.TYPE_CLASS_NUMBER).apply { setText("30") }
        page.addView(card(daysInput))
        page.addView(spacer(6))

        page.addView(label("Máximo de dispositivos (max_devices):", 13f, Color.LTGRAY, false))
        maxDevicesInput = inputField("1", InputType.TYPE_CLASS_NUMBER).apply { setText("1") }
        page.addView(card(maxDevicesInput))
        page.addView(spacer(8))

        generateKeyButton = actionButton("+ GERAR NOVA KEY", primaryPurple, 56, true) {
            onGenerateKeyClicked()
        }
        page.addView(generateKeyButton)
        page.addView(spacer(8))

        generatedKeyView = label("Nenhuma key gerada nesta sessão.", 14f, Color.rgb(215, 195, 240), false)
        page.addView(card(generatedKeyView))
        page.addView(spacer(6))

        copyKeyButton = actionButton("COPIAR KEY", buttonPurple, 46).apply {
            visibility = View.GONE
            setOnClickListener { copyGeneratedKey() }
        }
        page.addView(copyKeyButton)
        page.addView(spacer(14))

        page.addView(label("CELULARES NO SERVIDOR", 18f, Color.WHITE, true))
        refreshNodesButton = actionButton("ATUALIZAR LISTA DE NODES", primaryPurple, 52, true) {
            onRefreshNodesClicked()
        }
        page.addView(refreshNodesButton)
        page.addView(spacer(8))

        nodesSummaryView = label("Total: -", 14f, Color.WHITE, true)
        page.addView(card(nodesSummaryView))
        page.addView(spacer(8))

        nodesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        page.addView(nodesContainer)

        setContentView(scroll)
    }

    private fun onGenerateKeyClicked() {
        if (isBusy) return
        val token = currentTokenOrWarn() ?: return
        val days = daysInput.text.toString().trim().toIntOrNull()?.takeIf { it > 0 } ?: 30
        val maxDevices = maxDevicesInput.text.toString().trim().toIntOrNull()?.takeIf { it > 0 } ?: 1

        setBusy(true, "Gerando nova key no GBOX Cloud...")
        executor.execute {
            val result = apiClient.createKey(token, days, maxDevices)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isBusy = false
                updateButtonsEnabled()
                when (result) {
                    is ControllerApiResult.Success -> {
                        val json = JSONObject(result.body)
                        val key = json.optString("key", "")
                        val expires = json.optString("expires_at", "")
                        lastKey = key
                        if (key.isNotBlank()) {
                            generatedKeyView.text = "Key: $key\nExpira em: $expires"
                            copyKeyButton.visibility = View.VISIBLE
                            setStatus("Key gerada com sucesso!", Color.GREEN)
                        } else {
                            generatedKeyView.text = result.body
                            setStatus("Resposta recebida do servidor.", Color.GREEN)
                        }
                    }
                    is ControllerApiResult.Error -> {
                        setStatus(result.message, Color.rgb(255, 120, 120))
                    }
                }
            }
        }
    }

    private fun onRefreshNodesClicked() {
        if (isBusy) return
        val token = currentTokenOrWarn() ?: return

        setBusy(true, "Consultando dispositivos conectados...")
        executor.execute {
            val result = apiClient.listNodes(token)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isBusy = false
                updateButtonsEnabled()
                when (result) {
                    is ControllerApiResult.Success -> renderNodes(result.body)
                    is ControllerApiResult.Error -> setStatus(result.message, Color.rgb(255, 120, 120))
                }
            }
        }
    }

    private fun renderNodes(rawJson: String) {
        try {
            val root = JSONObject(rawJson)
            val total = root.optInt("total", 0)
            val nodes = root.optJSONArray("nodes") ?: JSONArray()

            nodesSummaryView.text = "Total de dispositivos cadastrados: $total"
            nodesContainer.removeAllViews()

            if (nodes.length() == 0) {
                nodesContainer.addView(card(label("Nenhum dispositivo conectado no servidor no momento.", 14f, Color.LTGRAY, false)))
            } else {
                for (i in 0 until nodes.length()) {
                    val item = nodes.opt(i)
                    val text = if (item is JSONObject) formatNodeObject(i + 1, item) else "Node ${i + 1}: $item"
                    nodesContainer.addView(card(label(text, 13f, Color.LTGRAY, false)))
                    nodesContainer.addView(spacer(8))
                }
            }
            setStatus("Lista atualizada com sucesso.", Color.GREEN)
        } catch (e: Exception) {
            setStatus("Erro ao ler resposta do servidor: ${e.localizedMessage}", Color.rgb(255, 120, 120))
        }
    }

    private fun formatNodeObject(index: Int, obj: JSONObject): String {
        val sb = StringBuilder("Dispositivo #$index\n")
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)?.toString() ?: ""
            sb.append("$k: $v\n")
        }
        return sb.toString().trimEnd()
    }

    private fun currentTokenOrWarn(): String? {
        val token = tokenInput.text.toString().trim()
        if (token.isEmpty()) {
            setStatus("Informe o x-admin-token primeiro.", Color.rgb(255, 193, 7))
            return null
        }
        storage.saveAdminToken(token)
        return token
    }

    private fun toggleTokenVisibility() {
        showToken = !showToken
        tokenInput.inputType = if (showToken) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        tokenInput.setSelection(tokenInput.text?.length ?: 0)
    }

    private fun copyGeneratedKey() {
        if (lastKey.isBlank()) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("GBOX Key", lastKey))
        setStatus("Key copiada: $lastKey", Color.GREEN)
    }

    private fun setBusy(busy: Boolean, message: String) {
        isBusy = busy
        setStatus(message, Color.rgb(210, 190, 235))
        updateButtonsEnabled()
    }

    private fun updateButtonsEnabled() {
        val enabled = !isBusy
        generateKeyButton.isEnabled = enabled
        refreshNodesButton.isEnabled = enabled
        generateKeyButton.alpha = if (enabled) 1f else 0.45f
        refreshNodesButton.alpha = if (enabled) 1f else 0.45f
    }

    private fun setStatus(text: String, color: Int) {
        statusView.text = text
        statusView.setTextColor(color)
    }

    private fun inputField(hintText: String, type: Int): EditText {
        return EditText(this).apply {
            hint = hintText
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setBackgroundColor(inputBg)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setSingleLine(true)
            inputType = type
        }
    }

    private fun actionButton(text: String, bgColor: Int, heightDp: Int, bold: Boolean = false, action: (() -> Unit)? = null): Button {
        return Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(bgColor)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            if (action != null) setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(-1, dp(heightDp))
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
    }

    private fun card(child: View): LinearLayout {
        return LinearLayout(this).apply {
            setBackgroundColor(panel)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(child)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
    }

    private fun spacer(dpHeight: Int): View {
        return View(this).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(dpHeight)) }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
