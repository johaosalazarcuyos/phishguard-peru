# Publicar el bot en un número oficial de WhatsApp

Hoy el bot responde desde el **número de prueba** que Meta da a cada app. Ese número solo puede escribir a los
teléfonos registrados como destinatarios de prueba. Para que cualquier persona le escriba, hay que pasar a un número
propio del negocio. **No hay que cambiar el código:** solo la configuración en Meta y cuatro variables en Render.

## 1. Requisitos previos

| Requisito | Detalle |
|---|---|
| Número propio | Una línea (celular o fija) que reciba SMS o llamadas para el código de verificación. No puede estar usándose en la app de WhatsApp ni en WhatsApp Business: si lo está, primero se elimina esa cuenta desde la app. |
| Portafolio de Meta Business | El mismo portafolio al que pertenece la app actual de PhishGuard. |
| Verificación del negocio | En Meta Business Suite → Configuración → Centro de seguridad. Se pide RUC y un documento del negocio (ficha RUC, recibo de servicios). Sin esta verificación, el nombre visible no se aprueba y hay límites de envío. |
| Nombre visible | Por ejemplo, «PhishGuard Perú». Debe coincidir con la marca del negocio verificado; Meta lo revisa. |
| Método de pago | Para responder a quien escribe primero (mensajes de servicio dentro de las 24 horas), Meta no cobra hoy. Igual pide una tarjeta registrada en la cuenta de WhatsApp Business. |

## 2. Pasos en Meta (los hace el responsable del negocio)

1. **WhatsApp Manager → Números de teléfono → Agregar número.** Escribir el nombre visible, la categoría y el número.
2. Confirmar el número con el código que llega por SMS o llamada.
3. Crear el **PIN de verificación en dos pasos** (6 dígitos) y guardarlo en un gestor de contraseñas.
4. Esperar que el nombre visible pase a **Aprobado**.
5. **Token permanente:** en Configuración del negocio → Usuarios del sistema, crear un usuario del sistema con rol
   administrador, asignarle la app y la cuenta de WhatsApp, y generar un token con los permisos
   `whatsapp_business_messaging` y `whatsapp_business_management`. El token temporal de la consola dura 24 horas y no
   sirve para producción.
6. Copiar el **Phone number ID** del número nuevo (WhatsApp → Configuración de la API).
7. Pasar la app de modo **Desarrollo** a **Publicada** (App Dashboard → Publicar). Para eso Meta pide una URL de
   política de privacidad.
8. El webhook (`https://phishguard-peru.onrender.com/webhook/whatsapp`) no cambia. Revisar que el campo `messages`
   siga suscrito.

## 3. Cambios en Render (Environment)

| Variable | Valor nuevo |
|---|---|
| `WHATSAPP_PHONE_NUMBER_ID` | El Phone number ID del número oficial |
| `WHATSAPP_ACCESS_TOKEN` | El token permanente del usuario del sistema |
| `WHATSAPP_TEST_RECIPIENTS` | Vacío: ya no hay destinatarios de prueba |
| `WHATSAPP_APP_SECRET` y `WHATSAPP_VERIFY_TOKEN` | Sin cambios, porque la app es la misma |

Al guardar, Render vuelve a desplegar el servicio.

## 4. Comprobación

1. Desde un celular que **no** esté en la lista de prueba, escribir «hola» al número oficial: debe llegar la bienvenida
   con el botón «Ver opciones».
2. Enviar un comprobante ficticio de `docs/pruebas/casos` y revisar que aparezca en el panel.
3. Escribir «dame el número del dueño»: debe responder «No puedo hacer eso», y el intento debe verse en Panel →
   Auditoría → categoría BOT.

## Aclaraciones

- **«Número oficial» no es lo mismo que la insignia verde.** La insignia (Meta Verified o cuenta de empresa oficial)
  es opcional, la otorga Meta a marcas reconocidas y no hace falta para que el bot funcione.
- Los botones y el menú de lista solo se pueden enviar como respuesta, dentro de las 24 horas desde el último mensaje
  del usuario. PhishGuard siempre responde a quien le escribe, así que no necesita plantillas aprobadas.
- Fuente: [Registro de números de teléfono empresariales (Meta)](https://developers.facebook.com/documentation/business-messaging/whatsapp/business-phone-numbers/registration/)
  y [Números de teléfono (Meta)](https://developers.secure.facebook.com/documentation/business-messaging/whatsapp/business-phone-numbers/phone-numbers).
