# PhishGuard Perú — Backend

Asistente por WhatsApp que ayuda a las MYPES a revisar comprobantes Yape/Plin.
Spring Boot 4.1 · Java 21 · H2 (desarrollo).

## Estado

| HU | Descripción | Estado |
|---|---|---|
| HU-02 | Recibir comprobantes Yape/Plin por WhatsApp | ✅ Implementada |
| HU-01 | Bienvenida y alcance | Mínima: responde a cualquier texto |
| HU-05 | Extraer datos visibles del comprobante | ✅ Implementada (OCR.space o Google Cloud Vision) |

### HU-02 — Criterios de aceptación cubiertos

1. Meta puede verificar el webhook (`GET /webhook/whatsapp`) con el token configurado.
2. Solo se aceptan notificaciones firmadas por Meta (`X-Hub-Signature-256`); el resto recibe 401.
3. Una imagen (o una imagen reenviada como documento) se descarga, se guarda en disco y se registra con:
   número del remitente, nombre, fecha, tipo, tamaño, hash SHA-256 y estado `RECIBIDO`.
4. El trabajador recibe un código (`PG-000001`) y un recordatorio: la captura no confirma el pago.
5. Si Meta reintenta la misma notificación, no se duplica el registro (id de mensaje único).
6. Archivos que no son JPG/PNG/WEBP o pesan más de 5 MB se rechazan con un mensaje claro.
7. Si falla la descarga, se registra `ERROR_RECEPCION` y se pide reenviar.
8. Audio, video, stickers, etc. reciben un aviso de que solo se aceptan imágenes.

### HU-05 — Lectura del comprobante (OCR)

Tras guardar la imagen, se envía al proveedor de OCR configurado en `OCR_PROVEEDOR` y del texto se extraen:
billetera, monto, fecha, hora, destinatario, código de seguridad, n.° de operación y últimos dígitos del celular.

- Estado `LEIDO` si hay monto, fecha y n.° de operación o código de seguridad; si faltan, `LECTURA_INSUFICIENTE`
  y se pide una captura más nítida.
- La respuesta al trabajador muestra los datos leídos y recuerda que **no confirman el pago**.
- Sin clave de OCR o si el OCR falla, el comprobante queda `RECIBIDO` y la recepción no se interrumpe.

| `OCR_PROVEEDOR` | Clave | Notas |
|---|---|---|
| `ocrspace` | `OCRSPACE_API_KEY` ([gratis](https://ocr.space/ocrapi/freekey)) | Sin tarjeta, 25 000/mes, imágenes ≤ 1 MB. Lo procesa un tercero: **solo comprobantes ficticios** |
| `vision` | `GOOGLE_VISION_API_KEY` | Previsto para producción; requiere facturación activa en Google Cloud |

Para probar: `docs/pruebas/yape-ficticio.jpg` (generado con `docs/pruebas/GenerarComprobante.java`).

## Puesta en marcha

### 1. Crear la app en Meta (una sola vez)

1. Entra a <https://developers.facebook.com/apps> → **Crear app** → caso de uso **"Conectarte con los clientes a través de WhatsApp"**.
2. Asóciala a un portafolio comercial (crea uno si no tienes).
3. En **WhatsApp → Configuración de la API**:
   - Copia el **Identificador del número de teléfono** (número de prueba que da Meta).
   - Genera el **Token de acceso temporal** (dura ~2 h). Para no renovarlo: business.facebook.com/settings →
     Usuarios del sistema → Agregar (Administrador) → Asignar activos (app y cuenta de WhatsApp, control total) →
     Generar token (caducidad *Nunca*, permisos `whatsapp_business_messaging` y `whatsapp_business_management`).
   - En **"Para"**, agrega y verifica los números de WhatsApp del equipo (máx. 5 con el número de prueba).
4. En **Configuración de la app → Básica**, copia la **Clave secreta de la app**.

### 2. Configurar secretos

```bash
cp .env.example .env
```

Completa `.env` con los valores anteriores. `WHATSAPP_VERIFY_TOKEN` lo inventas tú.

### 3. Levantar el backend

```bash
./mvnw spring-boot:run
```

En Windows (PowerShell/CMD): `mvnw.cmd spring-boot:run`

### 4. Exponerlo por HTTPS (Meta no acepta localhost)

Con Cloudflare (no requiere cuenta):

```bash
winget install --id Cloudflare.cloudflared
cloudflared tunnel --url http://localhost:8080
```

Copia la URL `https://xxxx.trycloudflare.com` que aparece.

### 5. Registrar el webhook en Meta

En **WhatsApp → Configuración → Webhook**:

- URL de devolución de llamada: `https://xxxx.trycloudflare.com/webhook/whatsapp`
- Token de verificación: el mismo `WHATSAPP_VERIFY_TOKEN`
- **Verificar y guardar**, luego **Administrar** → suscribirse al campo **`messages`**.

### 5.1 Conectar la cuenta de WhatsApp a la app (si los mensajes no llegan al backend)

Si los mensajes aparecen en "Revisa los webhooks de prueba" de Meta pero no en el log del backend,
la cuenta de WhatsApp Business no está conectada a la app. Se conecta una vez:

```bash
curl -X POST -H "Authorization: Bearer <WHATSAPP_ACCESS_TOKEN>" https://graph.facebook.com/v26.0/<ID_CUENTA_WHATSAPP_BUSINESS>/subscribed_apps
```

### 5.2 Usuarios con nombre de usuario de WhatsApp (solo número de prueba)

Si el WhatsApp de quien prueba tiene nombre de usuario, Meta no envía su teléfono, sino un identificador
(`PE.…`). El número de prueba solo responde a teléfonos de la lista autorizada, así que la respuesta falla
con `#131030`. Para ver el identificador completo, pon temporalmente `phishguard.log-payloads=true` en `.env`,
reinicia, envía un mensaje y búscalo en `from_user_id` (luego vuelve a `false`: registra datos personales).
Después asócialo con el teléfono autorizado en `.env`:

```
WHATSAPP_TEST_RECIPIENTS=PE.1234567890123456=51987654321
```

Con un número real de producción no hace falta.

### 6. Probar

Desde un número verificado, escribe al número de prueba:
- "hola" → mensaje de bienvenida.
- Una captura de comprobante → `✅ Recibimos tu comprobante (código PG-000001)…`

Registros: consola H2 en <http://localhost:8080/h2-console> (desactivada por defecto; actívala con `H2_CONSOLE=true` en `.env` y **solo con el túnel apagado**)
(JDBC URL `jdbc:h2:file:./data/phishguard;AUTO_SERVER=TRUE`, usuario `sa`, sin contraseña).
Imágenes: `storage/comprobantes/AAAA/MM/`.

## Pruebas

```bash
./mvnw test
```

## Estructura

```
whatsapp/     webhook, firma, cliente Cloud API, procesamiento y textos de respuesta
comprobante/  entidad, repositorio, servicio de recepción y almacenamiento de archivos
config/       propiedades (whatsapp.*, phishguard.*)
```

## Pendiente para siguientes HU

- HU-04: reintentos automáticos de descarga y estados intermedios.
- HU-03: texto con enlaces y códigos QR (hoy cualquier texto recibe la bienvenida).
- Datos personales (Ley 29733): definir el tiempo de conservación de imágenes y números.
