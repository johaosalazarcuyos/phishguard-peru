package pe.phishguard.agente

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Pantalla única del agente: vincular el celular con el panel (código de 8 caracteres), dar el permiso para leer
 * notificaciones, quitar la app del ahorro de batería y ver el estado de los envíos.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var ajustes: Ajustes
    private lateinit var estado: TextView
    private lateinit var permiso: Button
    private lateinit var bateria: LinearLayout
    private lateinit var bloqueVincular: LinearLayout
    private lateinit var url: EditText
    private lateinit var codigo: EditText
    private lateinit var acciones: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ajustes = Ajustes(this)

        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        estado = TextView(this).apply { textSize = 16f }
        permiso = boton("1. Dar permiso para leer notificaciones") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        bateria = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(boton("Quitar el ahorro de batería") { pedirSinRestriccionDeBateria() })
            addView(texto("Si tu celular es Samsung, Xiaomi, Huawei u Oppo, entra también a «Ajustes de la app» → " +
                    "Batería y elige «Sin restricciones» (o activa «Inicio automático»). Si no, el celular puede " +
                    "detener la app y los pagos dejarán de llegar al panel."))
            addView(boton("Abrir ajustes de la app") {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            })
        }

        url = EditText(this).apply {
            hint = "URL del panel"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(ajustes.urlPanel)
        }
        codigo = EditText(this).apply {
            hint = "Código del panel (ABCD-EFGH)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        bloqueVincular = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(texto("2. En el panel, entra a Ingresos → «Vincular un celular» y escribe aquí el código."))
            addView(url)
            addView(codigo)
            addView(boton("Vincular") { vincular() })
        }
        acciones = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(boton("Comprobar conexión con el panel") { comprobar() })
            addView(boton("Enviar pendientes ahora") { EnvioWorker.programar(this@MainActivity); refrescar() })
        }

        raiz.addView(estado)
        raiz.addView(permiso)
        raiz.addView(bateria)
        raiz.addView(bloqueVincular)
        raiz.addView(acciones)
        raiz.addView(texto("\nPrivacidad: esta app solo envía al panel las notificaciones que mencionan Yape o Plin " +
                "y un monto en soles. No lee ni envía tus chats, correos ni otros mensajes."))
        raiz.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 24)
        }, 0)
        val pantalla = ScrollView(this).apply { addView(raiz) }
        // Android 15+ dibuja de borde a borde: se deja espacio para la barra de estado y la de navegación
        ViewCompat.setOnApplyWindowInsetsListener(pantalla) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom)
            insets
        }
        setContentView(pantalla)
    }

    override fun onResume() {
        super.onResume()
        refrescar()
    }

    private fun tienePermiso(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    /** true si Android no va a dormir la app por ahorro de batería (Doze y optimización de la app). */
    private fun sinRestriccionDeBateria(): Boolean =
        (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    private fun pedirSinRestriccionDeBateria() {
        try {
            // Diálogo del sistema: «¿Permitir que la app se ejecute siempre en segundo plano?»
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: ActivityNotFoundException) {
            // Algunas marcas quitan ese diálogo: se abre la lista general de optimización de batería
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun refrescar() {
        val vinculado = ajustes.vinculado
        val conPermiso = tienePermiso()
        val conBateria = sinRestriccionDeBateria()
        estado.text = buildString {
            append(if (conPermiso) "✅ Permiso de notificaciones activo\n" else "⚠️ Falta el permiso de notificaciones\n")
            append(if (conBateria) "✅ Sin ahorro de batería\n" else "⚠️ El ahorro de batería puede detener la app\n")
            append(if (vinculado) "✅ Vinculado con el panel\n" else "⚠️ Sin vincular\n")
            append("Pendientes de enviar: ${Cola(this@MainActivity).tamano()}\n")
            ajustes.ultimoEnvio?.let { append("Último envío: $it\n") }
            if (vinculado && conPermiso && conBateria) append("\nTodo listo: los pagos de Yape y Plin llegarán al panel.")
        }
        permiso.visibility = if (conPermiso) View.GONE else View.VISIBLE
        bateria.visibility = if (conBateria) View.GONE else View.VISIBLE
        bloqueVincular.visibility = if (vinculado) View.GONE else View.VISIBLE
        acciones.visibility = if (vinculado) View.VISIBLE else View.GONE
    }

    private fun vincular() {
        val urlPanel = url.text.toString().trim().trimEnd('/')
        val cod = codigo.text.toString().trim()
        if (!urlPanel.startsWith("https://") || cod.length < 8) {
            mostrar("Revisa la URL (debe empezar con https://) y el código de 8 caracteres.")
            return
        }
        mostrar("Vinculando… (si el panel estaba dormido puede tardar hasta un minuto)")
        Thread {
            val r = runCatching { Api.vincular(urlPanel, cod, "${Build.MANUFACTURER} ${Build.MODEL}") }
            runOnUiThread {
                val respuesta = r.getOrNull()
                when {
                    respuesta == null -> mostrar("No se pudo conectar con el panel. Revisa el internet y la URL.")
                    respuesta.codigo == 200 -> {
                        ajustes.urlPanel = urlPanel
                        ajustes.token = respuesta.cuerpo.getString("token")
                        codigo.setText("")
                        refrescar()
                    }
                    else -> mostrar(respuesta.cuerpo.optString("error", "El panel rechazó el código."))
                }
            }
        }.start()
    }

    private fun comprobar() {
        val token = ajustes.token ?: return
        mostrar("Comprobando…")
        Thread {
            val r = runCatching { Api.estado(ajustes.urlPanel, token) }.getOrNull()
            runOnUiThread {
                when (r?.codigo) {
                    200 -> mostrar("✅ Conectado como «${r.cuerpo.optString("nombre")}».")
                    401 -> {
                        ajustes.token = null
                        refrescar()
                        mostrar("Este celular fue desvinculado desde el panel. Vincúlalo de nuevo.")
                    }
                    else -> mostrar("No se pudo conectar con el panel. Intenta en un momento.")
                }
            }
        }.start()
    }

    private fun mostrar(mensaje: String) {
        refrescar()
        estado.append("\n\n$mensaje")
    }

    private fun texto(t: String) = TextView(this).apply { text = t; setPadding(0, 24, 0, 8) }

    private fun boton(t: String, accion: () -> Unit) = Button(this).apply { text = t; setOnClickListener { accion() } }
}
