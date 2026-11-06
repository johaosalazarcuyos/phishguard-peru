# PhishGuard Perú — Backend

Asistente por WhatsApp que ayuda a las MYPES a revisar comprobantes Yape/Plin, con un panel administrador web.
Spring Boot 4.1 · Java 21 · PostgreSQL 17 + Flyway · Spring Security + Thymeleaf.

## Estado

| HU | Descripción | Estado |
|---|---|---|
| HU-01 | Definir bienvenida y alcance del asistente | ✅ Implementada |
| HU-02 | Recibir comprobantes Yape/Plin por WhatsApp | ✅ Implementada |
| HU-03 | Recibir mensajes, enlaces y capturas sospechosas | ✅ Implementada |
| HU-04 | Gestionar estado, error y reintento | ✅ Implementada |
| HU-05 | Extraer datos visibles del comprobante | ✅ Implementada (OCR.space o Google Cloud Vision) |
| HU-06 | Detectar inconsistencias de formato y datos | ✅ Implementada |
| HU-07 | Evaluar señales de posible alteración de imagen | ✅ Implementada (experimental: metadatos de editores) |
| HU-08 | Solicitar reenvío o validación adicional | ✅ Implementada |
| HU-09 | Validar dominio, subdominio e imitaciones de entidades | ✅ Implementada (sin reputación externa aún) |
| HU-10 | Detectar señales de phishing e ingeniería social en el texto | ✅ Implementada |
| HU-11 | Indicar cuando el origen no es verificable | ✅ Implementada |
| HU-12 | Emitir una alerta accionable | ✅ Implementada |
| HU-13 | Guiar la validación del ingreso real | ✅ Implementada |
| HU-14 | Estandarizar el resultado (alto, medio, bajo, no concluyente) | ✅ Implementada |
| HU-15 | Autenticar administradores con credenciales seguras | ✅ Implementada |
| HU-16 | Aplicar segundo factor de autenticación | ✅ Implementada (TOTP, obligatorio) |
| HU-17 | Recuperar contraseña mediante enlace seguro | ✅ Implementada (enlace por WhatsApp) |
| HU-18 | Controlar sesión, permisos y expiración | ✅ Implementada |
| HU-19 | Registrar y visualizar historial de consultas | ✅ Implementada |
| HU-20 | Buscar y filtrar consultas del historial | ✅ Implementada |
| HU-21 | Consultar detalle y trazabilidad de una revisión | ✅ Implementada |
| HU-22 | Consultar dominios oficiales registrados | ✅ Implementada |
| HU-23 | Registrar dominios oficiales verificados | ✅ Implementada |
| HU-24 | Retirar dominios sin borrar la trazabilidad | ✅ Implementada |
| HU-25 | Auditar cambios de la lista blanca | ✅ Implementada |
| HU-26 | Ejecutar pruebas funcionales, negativas y de seguridad | 🟡 En curso (pruebas automáticas del panel y del webhook) |

### Definición de terminado (SCRUM-03)

Una historia se considera terminada cuando:

1. Cumple sus criterios de aceptación.
2. Tiene pruebas automáticas y `./mvnw test` pasa completo.
3. Se probó de punta a punta por WhatsApp con el número de prueba, usando solo datos ficticios.
4. Ningún mensaje da a entender que un pago está confirmado.
5. No sube credenciales ni datos personales al repositorio (`.env`, `data/`, `storage/` excluidos).
6. Está en un commit con el código de la HU en el mensaje y el README actualizado.

### HU-01 — Bienvenida y alcance

La bienvenida explica qué revisa el asistente (comprobantes, enlaces y mensajes sospechosos) y qué no hace
(no confirma pagos, no bloquea, no revisa audios ni videos). Se envía en el primer contacto o ante "hola",
"ayuda", "menú"…; a "gracias" u "ok" se responde brevemente.

### HU-03 — Mensajes, enlaces y capturas sospechosas

- Detecta enlaces con y sin `https://` (`bit.ly/…`, `dominio.com/…`) y registra la consulta (`PM-000001`) como
  `MENSAJE`, `ENLACE` o `CAPTURA`.
- Una imagen con bastante texto y sin datos de pago se trata como captura de un mensaje (`NO_ES_COMPROBANTE`).
- La respuesta muestra los enlaces "desactivados" (`dominio[.]com`) y un consejo de seguridad.

### HU-04 — Estado, error y reintento

- Reintentos con espera creciente ante fallas temporales (red, 5xx, 429) en Meta y en el OCR; tiempos máximos
  en todas las llamadas externas.
- El trabajador consulta un envío escribiendo su código (`PG-000066`, `estado PM-4`); solo ve los suyos.
- "Visto" e indicador de "escribiendo…" mientras se procesa.

### HU-06 — Inconsistencias

Señales que se muestran al trabajador (no son una conclusión de fraude):

| Señal | Gravedad |
|---|---|
| N.° de operación ya registrado en otro comprobante | Alta |
| Imagen idéntica a otra ya enviada | Alta |
| Fecha u hora posterior a la actual (tolerancia 10 min) | Alta |
| Monto no válido (cero o negativo) | Alta |
| Comprobante de hace más de un día | Media |
| Yape sin código de seguridad (con lectura completa) | Media |

### HU-09, HU-10, HU-11 y HU-14 — Análisis y resultado

Cada mensaje o enlace recibe un resultado estándar, igual que los comprobantes:

| Resultado | Cuándo |
|---|---|
| 🔴 Riesgo alto | Alguna señal alta, o tres señales medias juntas |
| 🟠 Riesgo medio | Una o dos señales medias |
| 🟢 Riesgo bajo | Todos los enlaces son de webs oficiales y no hay señales (comprobante: leído sin señales) |
| ⚪ No concluyente | Sin señales, pero con un sitio desconocido o sin enlace (comprobante: lectura incompleta) |

- **Enlaces (HU-09):** catálogo de dominios oficiales en `analisis/Entidades` (SUNAT, gob.pe, BCP, Interbank,
  BBVA, Scotiabank, Banco de la Nación, Yape, Plin, Serpost). Señales altas: dominio que menciona o se parece
  a una entidad sin ser suyo, «@» que esconde el destino, dirección IP, letras de otros alfabetos. Medias:
  acortadores y terminaciones inusuales (.xyz, .online…).
- **Texto (HU-10):** pide claves o códigos (alta), urgencia, amenaza, premio e invitación a entrar a un enlace
  (medias), y suplantación: dice ser de una entidad con un enlace que no es suyo (alta).
- **Origen no verificable (HU-11):** un dominio que no es oficial ni tiene señales se informa como «no podemos
  verificar quién está detrás», nunca como seguro.

### HU-08 — Reenvío o validación adicional

- Si la captura no se lee, se dice qué faltó («no pude leer la fecha y el N.° de operación») y cómo tomar una
  captura legible (de pantalla, completa, sin recortes ni reflejos).
- Una captura enviada por el mismo usuario dentro de 30 minutos se enlaza a la anterior ilegible
  («reemplaza a PG-000012»).
- Si el reenvío tampoco se lee, no se piden más fotos: se pasa a validar el pago directamente en la app, con la
  guía de la HU-13.

### HU-12 y HU-13 — Alerta y guía de validación

- **Alerta (HU-12):** si un comprobante tiene señales, o un mensaje sale con riesgo medio o alto, la respuesta
  termina con «Qué hacer ahora»: pasos numerados (no entregar, no aceptar otra captura como prueba, no abrir el
  enlace, llamar al banco si ya se dieron datos, etc.).
- **Guía (HU-13):** cada comprobante leído trae «Cómo confirmar este pago» con sus propios datos (app de Yape o
  del banco de Plin, monto, fecha, hora y destinatario). Escribiendo *validar* (o «¿cómo verifico un yape?») se
  recibe la guía general. Un mensaje con enlace o una orden como «verifica tu cuenta Yape» no activa la guía:
  se analiza como consulta.

### HU-07 — Señales de posible alteración de imagen (experimental)

Busca en los metadatos de la imagen (EXIF, XMP, bloques de texto PNG) rastros de editores como Photoshop, PicsArt,
Snapseed o Canva, o un historial de ediciones XMP. Si aparece, se agrega la señal media «posible edición»: una
captura tomada en el celular no pasa por un editor. **Limitación:** WhatsApp suele quitar los metadatos de las
fotos (no de las enviadas como documento), así que no encontrar rastros no prueba nada.

### E05 — Panel administrador seguro (HU-15 a HU-18)

Panel web en `/panel` (en Render: `https://phishguard-peru.onrender.com/panel`).
- **HU-15:** contraseñas con BCrypt; mínimo 12 caracteres con letras y números y sin el usuario. El primer
  administrador se crea al arrancar desde `PANEL_ADMIN_USUARIO` y `PANEL_ADMIN_PASSWORD`, solo si no hay ninguno.
- **HU-16:** segundo factor TOTP **obligatorio** (Google o Microsoft Authenticator). En el primer ingreso se escanea
  un QR; el secreto se guarda solo después de confirmar un código. Un código no sirve dos veces.
- **HU-17:** «¿Olvidaste tu contraseña?» envía un enlace al WhatsApp del administrador (`PANEL_ADMIN_TELEFONO`).
  Token de 256 bits (en la base solo su hash), vence en 15 minutos, un solo uso, máximo 3 por hora y la misma
  respuesta exista o no el usuario. No desactiva el segundo factor. Con el número de prueba de Meta, el
  administrador debe haber escrito al bot en las últimas 24 horas.
- **HU-18:** bloqueo de 15 minutos tras 5 contraseñas o códigos incorrectos; sesión de 30 minutos sin actividad;
  una sola sesión por usuario; id de sesión nuevo al autenticarse; cookie `HttpOnly`, `Secure` y `SameSite=Strict`;
  CSRF en todos los formularios; cabeceras CSP, `X-Frame-Options` y `Referrer-Policy`. Roles: **Administrador**
  (todo) y **Auditor** (solo lectura). El webhook no usa sesión ni CSRF: lo protege su firma HMAC.
- **HU-18 · Usuarios:** sección «Usuarios», solo para administradores. Cada integrante tiene su propia cuenta:
  el administrador la crea con un rol y el sistema genera una **contraseña temporal** que se muestra una sola vez.
  En su primer ingreso la persona elige su contraseña y activa su propio 2FA. También se puede cambiar el rol,
  desactivar o reactivar (sin borrar), desbloquear y **restablecer el acceso** (temporal nueva y 2FA desde cero,
  p. ej., si perdió el celular). Desactivar, cambiar el rol, restablecer o recuperar la contraseña **cierra al
  instante** las sesiones abiertas de esa persona. Nadie puede modificarse a sí mismo y siempre queda al menos un
  administrador activo. Todo queda en la auditoría (categoría `USUARIOS`).

### E06 — Historial y trazabilidad (HU-19 a HU-21)

- **HU-19:** comprobantes, mensajes, enlaces y capturas en una sola lista con su resultado (HU-14). En la lista el
  teléfono se muestra enmascarado.
- **HU-20:** búsqueda por código, teléfono, N.° de operación, destinatario, dominio o texto (sin importar tildes ni
  mayúsculas); filtros por tipo, resultado y rango de fechas (por defecto, los últimos 30 días).
- **HU-21:** detalle con los datos leídos, la imagen (si sigue en el disco), las señales, la línea de tiempo
  (reenvíos de la HU-08, captura convertida en consulta) y **quién consultó el registro**, que queda en la auditoría.

### E07 — Lista blanca auditada (HU-22 a HU-25)

Los dominios oficiales pasaron del código a la tabla `dominio_oficial` (la migración V2 carga el catálogo
anterior). El análisis usa la lista vigente y un cambio se aplica al instante.
- **HU-22:** consulta con búsqueda, filtro activos/retirados y un probador de enlaces.
- **HU-23:** alta con la fuente de verificación obligatoria. Rechaza dominios mal escritos, genéricos (`com.pe`),
  con caracteres especiales (`xn--`), ya registrados, oficiales de otra entidad o que parecen imitar a otra.
- **HU-24:** retirar exige un motivo; la fila no se borra (queda quién, cuándo y por qué).
- **HU-25:** cada alta y retiro queda en `auditoria`, tabla de solo inserción (sin edición ni borrado desde la app).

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

Para probar: ver la [guía de pruebas](docs/pruebas/GUIA-DE-PRUEBAS.md) con casos ficticios y resultados esperados.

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

### 3. Levantar PostgreSQL y el backend

```bash
docker compose up -d
./mvnw spring-boot:run
```

`docker compose up -d` levanta PostgreSQL 17 en `localhost:5433` (base, usuario y clave `phishguard`). Requiere
Docker Desktop con WSL2. Flyway crea las tablas al arrancar a partir de `src/main/resources/db/migration`;
Hibernate solo verifica que coincidan (`ddl-auto=validate`). Un cambio de esquema va en una migración nueva
(`V2__descripcion.sql`), nunca editando una ya aplicada.

Sin Docker, como respaldo temporal, se puede usar H2 en modo PostgreSQL (ver `.env.example`).
Para correr también el backend en Docker: `docker compose --profile app up -d --build`.

En Windows (PowerShell/CMD): `mvnw.cmd spring-boot:run`

Con **Spring Boot DevTools** el backend se reinicia solo (en menos de un segundo) cada vez que se recompila el
código: con `./mvnw compile` en otra terminal o con *Build* en IntelliJ. Los cambios en `.env` sí requieren
reiniciarlo a mano (Ctrl + C y volver a ejecutarlo). DevTools no se incluye en el `.jar` de producción.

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

Registros: conéctate a PostgreSQL (`localhost:5433`, base `phishguard`) desde IntelliJ (*Database*) o DBeaver.
Estado del servicio: <http://localhost:8080/actuator/health>.
Imágenes: `storage/comprobantes/AAAA/MM/`.

## Pruebas

```bash
./mvnw test
```

Las pruebas usan H2 en memoria y aplican las mismas migraciones de Flyway, así que también verifican el esquema.

## Despliegue

El `Dockerfile` construye la imagen del backend. En la plataforma (Railway, Render u otra):
- Crear un PostgreSQL y definir `DB_URL` (formato `jdbc:postgresql://host:puerto/base`), `DB_USER` y `DB_PASSWORD`.
- Copiar las variables de `.env` (WhatsApp y OCR). El puerto se toma de `PORT`.
- Verificación de salud: `/actuator/health`.
- Configurar en Meta la URL fija `https://<servicio>/webhook/whatsapp`.
- Panel: definir `PANEL_ADMIN_USUARIO`, `PANEL_ADMIN_PASSWORD`, `PANEL_ADMIN_NOMBRE` y `PANEL_ADMIN_TELEFONO`;
  `PANEL_URL_BASE` con la URL pública y `PANEL_COOKIE_SEGURA=true` (ya en `render.yaml`).
- Las imágenes se guardan en `/data/comprobantes`: montar un volumen persistente ahí.

## Estructura

```
whatsapp/     webhook, firma, cliente Cloud API, procesamiento, clasificación de textos y respuestas
comprobante/  comprobantes: entidad, recepción, almacenamiento e inconsistencias (HU-06)
lectura/      OCR (OCR.space / Google Vision) y lectura de datos del comprobante (HU-05)
consulta/     mensajes, enlaces y capturas sospechosas (HU-03)
analisis/     dominios oficiales, señales de engaño y resultado estándar (HU-09, HU-10, HU-11, HU-14)
contacto/     primer contacto de cada usuario (HU-01)
config/       propiedades, reloj (America/Lima), clientes HTTP y reintentos (HU-04)
acceso/       panel: login, segundo factor, recuperación, sesión y roles (HU-15 a HU-18)
historial/    historial, búsqueda y detalle con trazabilidad (HU-19 a HU-21)
listablanca/  dominios oficiales: consulta, alta y retiro (HU-22 a HU-24)
auditoria/    registro de solo inserción (HU-18, HU-21, HU-25)
panel/        inicio del panel, página de auditoría y formatos de las plantillas
```

## Pendiente para siguientes HU

- Reputación externa de enlaces (por ejemplo Google Web Risk) detrás de un puerto, como el OCR.
- Lectura de códigos QR dentro de las imágenes.
- Datos personales (Ley 29733): definir el tiempo de conservación de imágenes y números.
