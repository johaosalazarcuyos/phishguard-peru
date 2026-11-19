package pe.phishguard.agente

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject

/**
 * Lee las notificaciones del celular del negocio y separa las de pagos de Yape y Plin.
 * <p>
 * Privacidad: solo salen del celular las notificaciones que mencionan Yape o Plin y un monto en soles. Las demás
 * (WhatsApp, correos, SMS…) se ignoran y nunca se envían. Si la app no está vinculada, no se guarda nada.
 */
class LectorNotificaciones : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || !Ajustes(this).vinculado) return
        val extras = sbn.notification.extras
        val titulo = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val texto = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (!esPosiblePago("$titulo $texto")) return

        Cola(this).agregar(JSONObject()
            .put("clave", "${sbn.key}|${sbn.postTime}")
            .put("paquete", sbn.packageName)
            .put("titulo", titulo.take(200))
            .put("texto", texto.take(500))
            .put("publicadoEn", sbn.postTime))
        EnvioWorker.programar(this)
    }

    companion object {
        private val BILLETERA = Regex("(?i)\\b(yape|plin)")
        private val MONTO = Regex("(?i)s/\\.?\\s?\\d")

        /** Primer filtro en el celular; el panel decide si de verdad es un ingreso. */
        fun esPosiblePago(texto: String): Boolean = BILLETERA.containsMatchIn(texto) && MONTO.containsMatchIn(texto)
    }
}
