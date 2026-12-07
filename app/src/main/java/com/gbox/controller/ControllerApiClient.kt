package com.gbox.controller

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed class ControllerApiResult {
    data class Success(val statusCode: Int, val body: String) : ControllerApiResult()
    data class Error(val message: String, val statusCode: Int? = null) : ControllerApiResult()
}

class ControllerApiClient(private val context: Context) {

    fun createKey(adminToken: String, days: Int, maxDevices: Int): ControllerApiResult {
        return request("POST", "/admin/keys?days=$days&max_devices=$maxDevices", adminToken)
    }

    fun listNodes(adminToken: String): ControllerApiResult {
        return request("GET", "/admin/nodes", adminToken)
    }

    fun createJob(adminToken: String, taskType: String, payload: JSONObject): ControllerApiResult {
        val body = JSONObject().apply {
            put("task_type", taskType)
            put("payload", payload)
        }
        return request("POST", "/admin/jobs", adminToken, body)
    }

    fun listJobs(adminToken: String, limit: Int = 20): ControllerApiResult {
        return request("GET", "/admin/jobs?limit=$limit", adminToken)
    }

    private fun request(
        method: String,
        path: String,
        adminToken: String,
        jsonBody: JSONObject? = null
    ): ControllerApiResult {
        if (!hasInternetConnection()) {
            return ControllerApiResult.Error("Sem conexão com a internet.")
        }

        var connection: HttpURLConnection? = null
        return try {
            val url = URL("${ControllerConfig.BASE_URL}$path")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = ControllerConfig.CONNECT_TIMEOUT_MS
                readTimeout = ControllerConfig.READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-admin-token", adminToken)
                if (method == "POST") {
                    doOutput = true
                    if (jsonBody != null) {
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    } else {
                        setFixedLengthStreamingMode(0)
                    }
                }
            }

            if (method == "POST") {
                connection.outputStream.use { os ->
                    if (jsonBody != null) {
                        os.write(jsonBody.toString().toByteArray(Charsets.UTF_8))
                        os.flush()
                    }
                }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""

            if (code in 200..299) {
                ControllerApiResult.Success(code, body)
            } else {
                val detail = extractFastApiDetail(body)
                val msg = when (code) {
                    400 -> "Requisição inválida (400): ${detail ?: "Confira os parâmetros."}"
                    401, 403 -> "Token de administrador inválido (401/403): ${detail ?: "Verifique o x-admin-token."}"
                    422 -> "Parâmetros inválidos (422): ${detail ?: "Confira os campos."}"
                    in 500..599 -> "Erro interno no servidor ($code): ${detail ?: "Tente novamente."}"
                    else -> "Erro do servidor ($code): ${detail ?: "Resposta inesperada."}"
                }
                ControllerApiResult.Error(msg, code)
            }
        } catch (_: UnknownHostException) {
            ControllerApiResult.Error("Servidor GBOX Cloud não encontrado. Verifique a internet.")
        } catch (_: SocketTimeoutException) {
            ControllerApiResult.Error("Tempo esgotado. O Render pode estar acordando; tente de novo.")
        } catch (_: ConnectException) {
            ControllerApiResult.Error("Falha ao conectar ao GBOX Cloud.")
        } catch (_: SSLException) {
            ControllerApiResult.Error("Erro SSL na conexão HTTPS.")
        } catch (e: IOException) {
            ControllerApiResult.Error("Erro de rede: ${e.localizedMessage ?: "falha"}")
        } catch (e: Exception) {
            ControllerApiResult.Error("Erro inesperado: ${e.localizedMessage ?: "desconhecido"}")
        } finally {
            connection?.disconnect()
        }
    }

    private fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun extractFastApiDetail(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return try {
            val json = JSONObject(rawBody)
            if (!json.has("detail")) return rawBody.take(160)
            val detail = json.get("detail")
            when (detail) {
                is String -> detail
                is JSONArray -> {
                    val list = mutableListOf<String>()
                    for (i in 0 until detail.length()) {
                        val msg = detail.optJSONObject(i)?.optString("msg")
                        if (!msg.isNullOrBlank()) list.add(msg)
                    }
                    if (list.isNotEmpty()) list.joinToString("; ") else rawBody.take(160)
                }
                else -> detail.toString()
            }
        } catch (_: Exception) {
            rawBody.take(160)
        }
    }
}
