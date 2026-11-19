package pe.phishguard.agente

import android.content.Context

/** Datos guardados en el celular: URL del panel, token del dispositivo y estado del último envío. */
class Ajustes(context: Context) {

    private val prefs = context.getSharedPreferences("phishguard", Context.MODE_PRIVATE)

    var urlPanel: String
        get() = prefs.getString("url", BuildConfig.URL_PANEL) ?: BuildConfig.URL_PANEL
        set(v) = prefs.edit().putString("url", v.trim().trimEnd('/')).apply()

    var token: String?
        get() = prefs.getString("token", null)
        set(v) = prefs.edit().putString("token", v).apply()

    var ultimoEnvio: String?
        get() = prefs.getString("ultimoEnvio", null)
        set(v) = prefs.edit().putString("ultimoEnvio", v).apply()

    val vinculado: Boolean get() = !token.isNullOrBlank()
}
