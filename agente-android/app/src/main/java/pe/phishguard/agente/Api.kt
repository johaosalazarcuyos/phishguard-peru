package pe.phishguard.agente

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Llamadas a la API del panel (/api/agente). Siempre por HTTPS. */
object Api {

    /** Resultado simple: código HTTP y cuerpo JSON (vacío si no hubo respuesta). */
    data class Respuesta(val codigo: Int, val cuerpo: JSONObject)

    fun vincular(urlPanel: String, codigo: String, modelo: String): Respuesta =
        llamar("$urlPanel/api/agente/vincular", "POST", null,
            JSONObject().put("codigo", codigo).put("modelo", modelo))

    fun enviar(urlPanel: String, token: String, notificaciones: List<JSONObject>): Respuesta =
        llamar("$urlPanel/api/agente/notificaciones", "POST", token,
            JSONObject().put("notificaciones", JSONArray(notificaciones)))

    fun estado(urlPanel: String, token: String): Respuesta =
        llamar("$urlPanel/api/agente/estado", "GET", token, null)

    private fun llamar(url: String, metodo: String, token: String?, cuerpo: JSONObject?): Respuesta {
        require(url.startsWith("https://")) { "La URL del panel debe empezar con https://" }
        val conexion = URL(url).openConnection() as HttpURLConnection
        try {
            conexion.requestMethod = metodo
            // El plan gratuito de Render puede tardar ~50 s en despertar
            conexion.connectTimeout = 60_000
            conexion.readTimeout = 60_000
            conexion.setRequestProperty("Accept", "application/json")
            token?.let { conexion.setRequestProperty("Authorization", "Bearer $it") }
            if (cuerpo != null) {
                conexion.doOutput = true
                conexion.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conexion.outputStream.use { it.write(cuerpo.toString().toByteArray(Charsets.UTF_8)) }
            }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val texto = flujo?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return Respuesta(codigo, runCatching { JSONObject(texto) }.getOrDefault(JSONObject()))
        } finally {
            conexion.disconnect()
        }
    }
}
