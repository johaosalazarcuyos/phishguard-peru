package pe.phishguard.agente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Notificaciones de pago pendientes de enviar al panel. Se guardan en el celular para no perder ingresos si no hay
 * internet o si el servidor está despertando; se borran solo cuando el panel confirma que las recibió.
 */
class Cola(context: Context) {

    private val prefs = context.getSharedPreferences("phishguard_cola", Context.MODE_PRIVATE)

    @Synchronized
    fun agregar(notificacion: JSONObject) {
        val lista = leer()
        if ((0 until lista.length()).none { lista.getJSONObject(it).optString("clave") == notificacion.optString("clave") }) {
            lista.put(notificacion)
            // Tope de seguridad: si el celular pasa días sin internet, se conservan las 500 más recientes
            while (lista.length() > MAX) lista.remove(0)
            guardar(lista)
        }
    }

    /** Hasta [cantidad] notificaciones, las más antiguas primero. */
    @Synchronized
    fun primeras(cantidad: Int): List<JSONObject> {
        val lista = leer()
        return (0 until minOf(cantidad, lista.length())).map { lista.getJSONObject(it) }
    }

    @Synchronized
    fun quitar(claves: Set<String>) {
        val lista = leer()
        val resto = JSONArray()
        for (i in 0 until lista.length()) {
            val n = lista.getJSONObject(i)
            if (n.optString("clave") !in claves) resto.put(n)
        }
        guardar(resto)
    }

    @Synchronized
    fun tamano(): Int = leer().length()

    private fun leer(): JSONArray = JSONArray(prefs.getString("cola", "[]"))

    private fun guardar(lista: JSONArray) = prefs.edit().putString("cola", lista.toString()).apply()

    companion object {
        private const val MAX = 500
    }
}
