# Guía de pruebas por WhatsApp

Todos los casos son **ficticios**: nombres, números de operación y dominios inventados. No usar comprobantes
reales de clientes (Ley 29733; con OCR.space las imágenes las procesa un tercero).

## 1. Generar las imágenes

Desde la carpeta del proyecto:

```bash
java docs/pruebas/GenerarCasosPrueba.java docs/pruebas/casos
```

Las fechas se calculan respecto del momento en que lo ejecutas, y cada generación usa números de operación
nuevos. **Vuelve a generarlas cada día de pruebas.** La carpeta `casos/` no se sube a git.

## 2. Imágenes (enviar como foto)

Siguen la disposición del texto de constancias reales (tarjeta de Yape y constancia bancaria de envío a Plin),
sin logos y con la franja "CASO DE PRUEBA · FICTICIO". Enviar en orden: el 02 depende del 01 y el 07 del 06.

| Archivo | Prueba | Respuesta esperada |
|---|---|---|
| `01-yape-correcto.jpg` | HU-05 | ✅ Datos leídos (Yape, S/ 35.00, hoy, código, operación), sin señales |
| `02-yape-operacion-repetida.jpg` | HU-06 | ⚠️ 🚩 "Este N.° de operación ya se registró antes (PG-… del 01)" |
| `03-yape-fecha-futura.jpg` | HU-06 | ⚠️ 🚩 "La fecha u hora del comprobante es posterior a la actual" |
| `04-yape-antiguo.jpg` | HU-06 | ⚠️ 🚩 "El comprobante es de hace 6 días…" |
| `05-yape-sin-codigo.jpg` | HU-06 | ⚠️ 🚩 "No se ve el código de seguridad…" |
| `06-plin-banco-correcto.jpg` | HU-05 | ✅ Datos leídos (Plin, S/ 80.00, hoy, operación alfanumérica). La hora es la del comprobante, no la de la barra del celular |
| `07-plin-banco-operacion-repetida.jpg` | HU-06 | ⚠️ 🚩 Operación ya registrada (PG-… del 06) |
| `08-yape-borroso.jpg` | HU-05 / HU-08 | ⚠️ "No encontré datos de un comprobante…" y pide una captura más nítida |
| `09-captura-chat-proveedor.jpg` | HU-03 | 🖼️ "La imagen no parece un comprobante…", código `PM-…` y el enlace `pagos-distribuidora-andina[.]xyz/pedido` |
| `10-foto-sin-texto.jpg` | HU-05 | ⚠️ "No encontré datos de un comprobante en esta imagen…" |
| `11-yape-borroso-leve.jpg` | HU-05 | ✅ Se lee igual: el OCR tolera un desenfoque leve. No marca "sin código" aunque los dígitos no se lean |
| `12-yape-movido.jpg` | HU-05 / HU-08 | ⚠️ "No pudimos leer todos sus datos", muestra el monto leído y pide una captura más nítida |
| `13-plin-banco-borroso.jpg` | HU-05 / HU-08 | ⚠️ Igual que el anterior, con la constancia bancaria |
| `14-chat-whatsapp-phishing.jpg` | HU-03 | 🖼️ Captura de un falso "Soporte Yape" que pide validar la cuenta y el código SMS; muestra el enlace `yape-validacion-cuentas[.]com/seguridad` |
| `15` a `20-yape-variado-*.jpg` | HU-05 | ✅ Comprobantes normales de hoy (distintos nombres y montos, de S/ 3.90 a S/ 1,200.00), sin señales. Los `-leve` tienen un desenfoque ligero y también se leen |
| `../sms-ficticio.jpg` | HU-03 | 🖼️ Captura con el enlace `sunat-pagos-online[.]com/deuda` |

Reenviar la misma imagen dos veces también debe mostrar 🚩 "Esta misma imagen ya se envió antes".

Si una captura no se pudo leer, la siguiente imagen se toma como su reemplazo ("🔁 Recibí la nueva captura;
reemplaza a PG-…"). Si tampoco se lee, el bot no pide más capturas y guía la verificación en la app (HU-08).
Para probar cada caso por separado, envía un texto entre una imagen ilegible y la siguiente, o usa otro número.

Si OCR.space responde `E571` (servicio gratuito saturado), el bot registra el comprobante y contesta "Quedó
registrado para revisión": es el comportamiento esperado ante la falla. Espera unos minutos y repite el caso.

### Comprobantes reales propios

Se pueden usar constancias **propias** (por ejemplo, un envío de S/ 1.00 a tu propio número) para validar la
lectura con formatos reales. No usar las de clientes ni terceros, y taparlas antes de ponerlas en el informe o
el demo. Mientras el OCR sea OCR.space, la imagen se procesa en sus servidores.

## 3. Textos (copiar y pegar)

| Mensaje | Prueba | Respuesta esperada |
|---|---|---|
| `hola` | HU-01 | Bienvenida con "Puedes enviarme" y "Lo que no hago" |
| `ayuda` | HU-01 | Bienvenida |
| `gracias` | HU-01 | "¡Con gusto! 🙌 …" |
| `SUNAT: su RUC tiene una deuda pendiente, regularice hoy en sunat-pagos-online.com/deuda` | HU-03 | 🔗 `PM-…`, enlace desactivado y consejo de seguridad |
| `Su paquete esta retenido en aduanas, pague S/ 9.90 en bit.ly/serpost-pe` | HU-03 | 🔗 `PM-…` con `bit[.]ly/serpost-pe` |
| `Hola, soy de soporte de Yape, necesito el código que te llegó por SMS para validar tu cuenta` | HU-03 | 📝 Mensaje registrado `PM-…` y consejo |
| `cuanto cuesta` | HU-03 | "No estoy seguro de qué necesitas…" (texto muy corto, no se registra) |
| El código `PG-…` que recibiste | HU-04 | Estado del comprobante, con sus datos y señales |
| El código `PM-…` que recibiste | HU-04 | Estado del mensaje con su nivel de riesgo y los enlaces revisados |
| `PG-999999` | HU-04 | "No encontré ese código entre tus envíos…" |
| Un audio o un sticker | HU-01 | "Ese tipo de mensaje no lo puedo revisar…" |

## 4. Qué revisar en la terminal del backend

Por cada mensaje deben aparecer `Mensaje … recibido` y `Respuesta enviada a ***…`. Si aparece
`falla temporal (intento 1/3)` seguido de una respuesta, el reintento de la HU-04 funcionó.
