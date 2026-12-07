package com.gbox.controller

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
    private var selectedTaskType = "cpu_benchmark"

    private lateinit var statusView: TextView
    private lateinit var tokenInput: EditText
    private lateinit var daysInput: EditText
    private lateinit var maxDevicesInput: EditText
    private lateinit var generateKeyButton: Button
    private lateinit var generatedKeyView: TextView
    private lateinit var copyKeyButton: Button
    private lateinit var shareKeyButton: Button
    private lateinit var refreshNodesButton: Button
    private lateinit var nodesSummaryView: TextView
    private lateinit var nodesContainer: LinearLayout

    private lateinit var taskCpuBtn: Button
    private lateinit var taskHttpBtn: Button
    private lateinit var taskTextBtn: Button
    private lateinit var taskParamInput: EditText
    private lateinit var sendJobButton: Button
    private lateinit var refreshJobsButton: Button
    private lateinit var jobsSummaryView: TextView
    private lateinit var jobsContainer: LinearLayout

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
        page.addView(actionButton("Mostrar / Ocultar token", buttonPurple, 44) { toggleTokenVisibility() })
        page.addView(spacer(6))
        page.addView(actionButton("Limpar token salvo", dangerBg, 44) {
            storage.clearAdminToken()
            tokenInput.setText("")
            setStatus("Token removido deste aparelho.", Color.LTGRAY)
        })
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

        generateKeyButton = actionButton("+ GERAR NOVA KEY", primaryPurple, 54, true) { onGenerateKeyClicked() }
        page.addView(generateKeyButton)
        page.addView(spacer(8))

        generatedKeyView = label("Nenhuma key gerada nesta sessão.", 14f, Color.rgb(215, 195, 240), false)
        page.addView(card(generatedKeyView))
        page.addView(spacer(6))

        copyKeyButton = actionButton("COPIAR KEY", buttonPurple, 44).apply {
            visibility = View.GONE
            setOnClickListener { copyGeneratedKey() }
        }
        page.addView(copyKeyButton)
        page.addView(spacer(6))

        shareKeyButton = actionButton("COMPARTILHAR KEY", buttonPurple, 44).apply {
            visibility = View.GONE
            setOnClickListener { shareGeneratedKey() }
        }
        page.addView(shareKeyButton)
        page.addView(spacer(14))

        page.addView(label("ENVIAR TAREFA PARA OS NODES", 18f, Color.WHITE, true))
        taskCpuBtn = actionButton("Benchmark CPU", primaryPurple, 44) { selectTaskType("cpu_benchmark") }
        taskHttpBtn = actionButton("Checar URL", buttonPurple, 44) { selectTaskType("http_check") }
        taskTextBtn = actionButton("Analisar Texto", buttonPurple, 44) { selectTaskType("text_stats") }
        page.addView(taskCpuBtn)
        page.addView(spacer(6))
        page.addView(taskHttpBtn)
        page.addView(spacer(6))
        page.addView(taskTextBtn)
        page.addView(spacer(8))

        taskParamInput = inputField("Iterações (10000 a 5000000)", InputType.TYPE_CLASS_NUMBER)
        page.addView(card(taskParamInput))
        page.addView(spacer(8))

        sendJobButton = actionButton("ENVIAR TAREFA", primaryPurple, 54, true) { onSendJobClicked() }
        page.addView(sendJobButton)
        page.addView(spacer(6))

        refreshJobsButton = actionButton("ATUALIZAR RESULTADOS", buttonPurple, 46, true) { onRefreshJobsClicked() }
        page.addView(refreshJobsButton)
        page.addView(spacer(8))

        jobsSummaryView = label("Tarefas: -", 14f, Color.WHITE, true)
        page.addView(card(jobsSummaryView))
        page.addView(spacer(8))

        jobsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(jobsContainer)
        page.addView(spacer(14))

        page.addView(label("CELULARES NO SERVIDOR", 18f, Color.WHITE, true))
        refreshNodesButton = actionButton("ATUALIZAR LISTA DE NODES", primaryPurple, 52, true) { onRefreshNodesClicked() }
        page.addView(refreshNodesButton)
        page.addView(spacer(8))

        nodesSummaryView = label("Total: -", 14f, Color.WHITE, true)
        page.addView(card(nodesSummaryView))
        page.addView(spacer(8))

        nodesContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(nodesContainer)

        setContentView(scroll)
        selectTaskType("cpu_benchmark")
    }

    private fun selectTaskType(type: String) {
        selectedTaskType = type
        taskCpuBtn.setBackgroundColor(if (type == "cpu_benchmark") primaryPurple else buttonPurple)
        taskHttpBtn.setBackgroundColor(if (type == "http_check") primaryPurple else buttonPurple)
        taskTextBtn.setBackgroundColor(if (type == "text_stats") primaryPurple else buttonPurple)

        when (type) {
            "cpu_benchmark" -> {
                taskParamInput.hint = "Iterações (10000 a 5000000)"
                taskParamInput.inputType = InputType.TYPE_CLASS_NUMBER
                taskParamInput.setText("500000")
            }
            "http_check" -> {
                taskParamInput.hint = "URL (ex: https://gbox-cloud-2.onrender.com/health)"
                taskParamInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                taskParamInput.setText("https://gbox-cloud-2.onrender.com/health")
            }
            "text_stats" -> {
                taskParamInput.hint = "Texto para o Node analisar"
                taskParamInput.inputType = InputType.TYPE_CLASS_TEXT
                taskParamInput.setText("Teste GBOX processamento distribuido")
            }
        }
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
                        lastKey = json.optString("key", "")
                        val expires = json.optString("expires_at", "")
                        if (lastKey.isNotBlank()) {
                            generatedKeyView.text = "Key: $lastKey\nExpira em: $expires"
                            copyKeyButton.visibility = View.VISIBLE
                            shareKeyButton.visibility = View.VISIBLE
                            setStatus("Key gerada com sucesso!", Color.GREEN)
                        } else {
                            generatedKeyView.text = result.body
                            setStatus("Resposta recebida do servidor.", Color.GREEN)
                        }
                    }
                    is ControllerApiResult.Error -> setStatus(result.message, Color.rgb(255, 120, 120))
                }
            }
        }
    }

    private fun onSendJobClicked() {
        if (isBusy) return
        val token = currentTokenOrWarn() ?: return
        val rawParam = taskParamInput.text.toString().trim()

        val payload = JSONObject()
        when (selectedTaskType) {
            "cpu_benchmark" -> {
                val iterations = rawParam.toIntOrNull()?.coerceIn(10_000, 5_000_000) ?: 500_000
                payload.put("iterations", iterations)
            }
            "http_check" -> {
                if (!(rawParam.startsWith("https://") || rawParam.startsWith("http://"))) {
                    setStatus("Informe uma URL começando com http:// ou https://", Color.rgb(255, 193, 7))
                    return
                }
                payload.put("url", rawParam)
            }
            "text_stats" -> {
                if (rawParam.isEmpty()) {
                    setStatus("Digite um texto para enviar na tarefa.", Color.rgb(255, 193, 7))
                    return
                }
                payload.put("text", rawParam)
            }
        }

        setBusy(true, "Enviando tarefa para a fila do GBOX Cloud...")
        executor.execute {
            val createResult = apiClient.createJob(token, selectedTaskType, payload)
            val listResult = if (createResult is ControllerApiResult.Success) apiClient.listJobs(token) else null
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isBusy = false
                updateButtonsEnabled()
                when (createResult) {
                    is ControllerApiResult.Success -> {
                        val jobId = JSONObject(createResult.body).optString("job_id", "")
                        if (listResult is ControllerApiResult.Success) {
                            renderJobs(listResult.body)
                        }
                        setStatus("Tarefa $jobId criada! Aguarde um Node executar e toque em Atualizar Resultados.", Color.GREEN)
                    }
                    is ControllerApiResult.Error -> setStatus(createResult.message, Color.rgb(255, 120, 120))
                }
            }
        }
    }

    private fun onRefreshJobsClicked() {
        if (isBusy) return
        val token = currentTokenOrWarn() ?: return

        setBusy(true, "Buscando resultados das tarefas...")
        executor.execute {
            val result = apiClient.listJobs(token)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                isBusy = false
                updateButtonsEnabled()
                when (result) {
                    is ControllerApiResult.Success -> renderJobs(result.body)
                    is ControllerApiResult.Error -> setStatus(result.message, Color.rgb(255, 120, 120))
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

    private fun renderJobs(rawJson: String) {
        try {
            val root = JSONObject(rawJson)
            val total = root.optInt("total", 0)
            val jobs = root.optJSONArray("jobs") ?: JSONArray()

            jobsSummaryView.text = "Últimas tarefas na fila: $total"
            jobsContainer.removeAllViews()

            if (jobs.length() == 0) {
                jobsContainer.addView(card(label("Nenhuma tarefa enviada ainda.", 14f, Color.LTGRAY, false)))
            } else {
                for (i in 0 until jobs.length()) {
                    val obj = jobs.optJSONObject(i) ?: continue
                    val id = obj.optString("job_id", "")
                    val type = obj.optString("task_type", "")
                    val st = obj.optString("status", "")
                    val model = obj.optString("assigned_model", "").ifBlank { obj.optString("assigned_device_id", "Aguardando Node") }
                    val dur = if (obj.isNull("duration_ms")) "-" else "${obj.optInt("duration_ms")} ms"
                    val res = if (obj.isNull("result")) "-" else obj.opt("result").toString()
                    val err = obj.optString("error", "")

                    val text = "Tarefa: $id ($type)\n" +
                        "Status: $st\n" +
                        "Executado por: $model\n" +
                        "Tempo: $dur\n" +
                        "Resultado: $res" +
                        if (err.isNotBlank()) "\nErro: $err" else ""

                    jobsContainer.addView(card(label(text, 13f, Color.LTGRAY, false)))
                    jobsContainer.addView(spacer(8))
                }
            }
            setStatus("Tarefas atualizadas.", Color.GREEN)
        } catch (e: Exception) {
            setStatus("Erro ao ler tarefas: ${e.localizedMessage}", Color.rgb(255, 120, 120))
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
                nodesContainer.addView(card(label("Nenhum dispositivo cadastrado no momento.", 14f, Color.LTGRAY, false)))
            } else {
                for (i in 0 until nodes.length()) {
                    val item = nodes.opt(i)
                    val text = if (item is JSONObject) formatNodeObject(i + 1, item) else "Node ${i + 1}: $item"
                    nodesContainer.addView(card(label(text, 13f, Color.LTGRAY, false)))
                    nodesContainer.addView(spacer(8))
                }
            }
            setStatus("Lista de Nodes atualizada.", Color.GREEN)
        } catch (e: Exception) {
            setStatus("Erro ao ler nodes: ${e.localizedMessage}", Color.rgb(255, 120, 120))
        }
    }

    private fun formatNodeObject(index: Int, obj: JSONObject): String {
        val sb = StringBuilder("Dispositivo #$index\n")
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            sb.append("$k: ${obj.opt(k)?.toString() ?: ""}\n")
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

    private fun shareGeneratedKey() {
        if (lastKey.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, lastKey)
        }
        startActivity(Intent.createChooser(intent, "Compartilhar Key GBOX"))
    }

    private fun setBusy(busy: Boolean, message: String) {
        isBusy = busy
        setStatus(message, Color.rgb(210, 190, 235))
        updateButtonsEnabled()
    }

    private fun updateButtonsEnabled() {
        val enabled = !isBusy
        generateKeyButton.isEnabled = enabled
        sendJobButton.isEnabled = enabled
        refreshJobsButton.isEnabled = enabled
        refreshNodesButton.isEnabled = enabled
        generateKeyButton.alpha = if (enabled) 1f else 0.45f
        sendJobButton.alpha = if (enabled) 1f else 0.45f
        refreshJobsButton.alpha = if (enabled) 1f else 0.45f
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

    private fun spacer(dpHeight: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(dpHeight)) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
