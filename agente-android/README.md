# PhishGuard Agente (app Android)

El **agente móvil** de PhishGuard. Se instala en el celular del negocio donde llegan los Yape y Plin. Lee las
notificaciones de ingreso y las envía al panel: así el bot de WhatsApp puede confirmar si el pago de un comprobante
llegó de verdad, y al cierre del día envía el reporte de ingresos.

Yape no tiene una API pública para consultar ingresos; por eso se usan las notificaciones del propio celular.

## Requisitos
- Android 8.0 o superior. iPhone no permite que una app lea las notificaciones de otras.
- [Android Studio](https://developer.android.com/studio) para compilar e instalar la app.

## Compilar e instalar
1. En Android Studio: **File → Open** y elegir esta carpeta (`agente-android`). Esperar a que termine de sincronizar
   Gradle; si ofrece actualizar versiones del plugin, se puede aceptar.
2. En el celular: **Ajustes → Acerca del teléfono → tocar 7 veces «Número de compilación»** para activar las opciones
   de desarrollador, y activar **Depuración USB**.
3. Conectar el celular por USB y pulsar **Run ▶**. También se puede generar el APK con **Build → Build APK(s)** y
   pasarlo al celular.

## Usar
1. Abrir la app y tocar **«Dar permiso para leer notificaciones»**. En Ajustes, activar *PhishGuard Agente*.
   Luego tocar **«Quitar el ahorro de batería»** y aceptar. En Samsung, Xiaomi, Huawei u Oppo, además:
   **«Abrir ajustes de la app» → Batería → «Sin restricciones»** (o activar «Inicio automático»). Sin esto, el
   celular puede detener la app en segundo plano y los pagos dejan de llegar.
2. En el panel web: **Ingresos → Celulares del negocio → «Vincular un celular»**. Aparece un código de 8 caracteres
   (vence en 10 minutos y sirve una sola vez).
3. Escribir el código en la app y tocar **Vincular**.
4. Listo: cada Yape o Plin que llegue aparece en **Panel → Ingresos** y el bot lo usa para verificar comprobantes.

## Privacidad y seguridad
- Solo salen del celular las notificaciones que mencionan **Yape o Plin y un monto en soles**. Los chats, correos y
  otras notificaciones nunca se envían.
- La conexión es solo por **HTTPS**. El celular se identifica con un token propio que el panel guarda como hash.
- Desde el panel se puede **desvincular** un celular en cualquier momento; su token deja de funcionar al instante.
- Si no hay internet, los ingresos se guardan en el celular y se envían cuando vuelve la conexión.

## Cómo se interpreta la notificación
La app no interpreta el texto: lo hace el panel (`NotificacionParser`). Así, si Yape o un banco cambian el formato de
sus notificaciones, se corrige en el servidor sin reinstalar la app.
