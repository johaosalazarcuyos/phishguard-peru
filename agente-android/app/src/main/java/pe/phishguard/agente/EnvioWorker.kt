package pe.phishguard.agente

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Envía al panel las notificaciones guardadas. Android lo ejecuta cuando hay internet y lo reintenta solo si falla.
 */
class EnvioWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val ajustes = Ajustes(applicationContext)
        val token = ajustes.token ?: return Result.success()
        val cola = Cola(applicationContext)
        while (cola.tamano() > 0) {
            val lote = cola.primeras(LOTE)
            val respuesta = runCatching { Api.enviar(ajustes.urlPanel, token, lote) }.getOrNull()
                ?: return Result.retry()
            when {
                respuesta.codigo in 200..299 -> {
                    cola.quitar(lote.map { it.optString("clave") }.toSet())
                    ajustes.ultimoEnvio = DateFormat.getDateTimeInstance().format(Date()) +
                        " · ${respuesta.cuerpo.optInt("ingresos")} ingresos"
                }
                respuesta.codigo == 401 -> {
                    // Lo desvincularon desde el panel: se deja de enviar
                    ajustes.token = null
                    return Result.failure()
                }
                else -> return Result.retry()
            }
        }
        return Result.success()
    }

    companion object {
        private const val LOTE = 50
        private const val NOMBRE = "envio-ingresos"

        fun programar(context: Context) {
            val trabajo = OneTimeWorkRequestBuilder<EnvioWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // Si ya hay un envío pendiente, se suma a ese: lee toda la cola
            WorkManager.getInstance(context).enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.KEEP, trabajo)
        }
    }
}
