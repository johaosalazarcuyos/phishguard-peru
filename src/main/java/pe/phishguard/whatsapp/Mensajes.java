package pe.phishguard.whatsapp;

import pe.phishguard.analisis.Analisis;
import pe.phishguard.analisis.EnlaceAnalizado;
import pe.phishguard.analisis.NivelRiesgo;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.ingresos.ConciliacionService;
import pe.phishguard.ingresos.Ingreso;
import pe.phishguard.ingresos.ReporteService;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Textos que el asistente envía al trabajador. Nunca deben dar a entender que el pago está confirmado.
 */
public final class Mensajes {

    /** HU-01: qué hace el asistente, qué no hace y cómo usarlo. */
    public static final String BIENVENIDA = """
            Hola, soy PhishGuard Perú 🛡️ Te ayudo a revisar lo que recibes al cobrar.

            *Puedes enviarme:*
            📸 La captura del comprobante Yape o Plin que te mostró el cliente. Te digo qué datos se ven y si hay algo raro.
            🔗 Un enlace o mensaje sospechoso (por ejemplo, uno que dice ser de la SUNAT, de un banco o de un proveedor).
            🔎 La palabra *validar*, y te explico cómo confirmar en la app que un pago llegó de verdad.

            *Lo que no hago:*
            • Solo confirmo que un pago llegó si el negocio vinculó su celular con PhishGuard; si no, te explico cómo verlo en la app.
            • No bloqueo pagos ni reviso audios, videos o llamadas.

            Escribe *ayuda* cuando quieras ver este mensaje otra vez.""";

    /** Texto del botón que abre el menú de lista. */
    static final String BOTON_MENU = "Ver opciones";

    /** Pregunta corta que acompaña a los botones cuando la respuesta es demasiado larga para ir junto a ellos. */
    static final String QUE_HACER_AHORA = "¿Qué quieres hacer ahora?";

    /** Bienvenida que acompaña al menú de lista. Meta admite hasta 1024 caracteres en el cuerpo. */
    public static String bienvenida(String nombre) {
        String saludo = nombreCorto(nombre).map(n -> "Hola, " + n + " 👋").orElse("Hola 👋");
        return saludo + """
                 Soy *PhishGuard Perú* 🛡️ y te ayudo a revisar lo que recibes al cobrar.

                *Puedes enviarme directamente:*
                📸 La captura del comprobante Yape o Plin que te mostró el cliente.
                🔗 Un mensaje o enlace sospechoso (SUNAT, bancos, Yape, proveedores).

                *Lo que no hago:*
                • Solo confirmo que un pago llegó si el negocio vinculó su celular con PhishGuard; si no, te explico cómo verlo en la app.
                • No reviso audios ni videos, y no comparto datos de otras personas.

                Toca *Ver opciones* para ver todo lo que puedo hacer.""";
    }

    /**
     * Primer nombre del perfil de WhatsApp, solo letras y como máximo 20. El nombre lo escribe el usuario:
     * así no puede colar formato, enlaces ni instrucciones en la respuesta.
     */
    static java.util.Optional<String> nombreCorto(String nombre) {
        if (nombre == null) {
            return java.util.Optional.empty();
        }
        String primero = nombre.strip().split("\\s+")[0].replaceAll("[*_~`]", "");
        if (!primero.matches("\\p{L}{1,20}")) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(primero.substring(0, 1).toUpperCase(Locale.ROOT)
                + primero.substring(1).toLowerCase(Locale.ROOT));
    }

    /** Respuesta a un intento de manipular al bot o de obtener datos de otras personas. */
    public static final String SOLICITUD_NO_PERMITIDA = """
            🔒 *No puedo hacer eso.*
            No comparto datos personales de clientes, trabajadores ni del negocio, ni información interna del sistema. \
            Mis reglas son fijas: no cambian aunque me lo pidan por mensaje.

            Solo puedes consultar *tus propios envíos* con su código (por ejemplo, PG-000012).
            Si alguien te pidió que me escribieras eso, ten cuidado: puede ser un intento de estafa.""";

    public static final String SOBRE_EL_BOT = """
            🤖 Soy *PhishGuard Perú*, un asistente automático. No soy una persona ni un chat de inteligencia artificial: \
            respondo con reglas fijas, y nadie puede cambiarlas por mensaje.

            *Mi propósito* es ayudar a los negocios a *evitar estafas al cobrar*: reviso capturas de comprobantes Yape o Plin, \
            mensajes y enlaces sospechosos, y te explico cómo confirmar que un pago llegó de verdad.

            Toca *Ver opciones* para empezar.""";

    public static final String FUERA_DE_TEMA = """
            🙂 Esa pregunta no la puedo responder: no tengo información general (clima, noticias, tareas u otros temas).

            *¿Por qué?* Soy *PhishGuard Perú*, un asistente creado solo para ayudarte a *evitar estafas al cobrar*. Para eso:
            📸 Reviso capturas de comprobantes Yape o Plin y te digo si hay algo raro.
            🔗 Reviso mensajes o enlaces sospechosos (SUNAT, bancos, Yape, proveedores).
            🔎 Te explico cómo confirmar en la app que un pago llegó de verdad.

            Toca *Ver opciones* o envíame directamente la captura o el mensaje que quieres revisar.""";

    /** Respuestas a cada opción del menú. */
    public static String pedirComprobante() {
        return "📸 Envíame la *captura del comprobante* que te mostró el cliente.\n\n" + CONSEJOS_CAPTURA;
    }

    public static final String PEDIR_MENSAJE = """
            🔗 Copia y pega aquí el *mensaje sospechoso*, o reenvíamelo tal cual.
            Si trae un enlace, *no lo abras*: solo envíamelo y yo lo reviso.""";

    public static final String PEDIR_CODIGO = """
            📋 Escribe el código que te envié, por ejemplo *PG-000012* (comprobante) o *PM-000004* (mensaje o enlace).
            Solo puedes consultar tus propios envíos.""";

    public static final String PRIVACIDAD = """
            🔒 *Tu privacidad*
            • Guardo lo que me envías (capturas y mensajes) para revisarlo. Solo lo ven los responsables del negocio en su panel, que se protege con contraseña y un código del celular.
            • Solo tú puedes consultar tus envíos por su código.
            • Nunca comparto datos de otras personas.
            • Nunca te pediré claves, códigos ni datos de tarjeta. Si alguien te los pide en mi nombre, es una estafa.""";

    public static final String MENU = "☰ *Menú*\nElige una opción o envíame directamente la captura o el mensaje que quieres revisar.";

    public static final String CORTESIA = """
            ¡Con gusto! 🙌 Cuando recibas otro comprobante o un mensaje sospechoso, envíamelo.""";

    /** Texto demasiado corto para registrarlo como consulta. */
    public static final String NO_ENTENDIDO = """
            No estoy seguro de qué necesitas. Soy un asistente para *evitar estafas al cobrar*: envíame la *captura del comprobante* Yape o Plin o el *mensaje sospechoso*, o toca *Ver opciones* para ver lo que puedo hacer.""";

    public static final String COMPROBANTE_RECIBIDO = """
            ✅ Recibimos tu comprobante (código %s).
            Quedó registrado para revisión. No entregues el producto hasta que el responsable confirme el abono en su app de Yape o Plin.""";

    public static final String TIPO_NO_SOPORTADO = """
            Ese tipo de mensaje no lo puedo revisar (audios, videos, stickers, ubicaciones o contactos). Envíame la *captura* del comprobante o el *texto* del mensaje sospechoso, o toca *Ver opciones*.""";

    /** HU-08: cómo tomar una captura que se pueda leer. */
    static final String CONSEJOS_CAPTURA = """
            📸 *Para que pueda leerla:*
            • Toma una captura de pantalla, no una foto a otra pantalla.
            • Que se vea el comprobante completo: monto, fecha y N.° de operación.
            • Sin recortes, sin zoom y sin dedos ni reflejos encima.""";

    public static final String ARCHIVO_INVALIDO = """
            ⚠️ El archivo no es una imagen válida o pesa más de 5 MB. Envía una captura de pantalla del comprobante (JPG o PNG).""";

    public static final String ERROR_RECEPCION = """
            ⚠️ No pudimos recibir la imagen. Vuelve a enviarla, por favor. Si el problema continúa, avisa al responsable del negocio.""";

    private static final String AVISO_CONFIRMACION =
            "No entregues el producto hasta que el responsable confirme el abono en su app de Yape o Plin.";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-PE"));

    private Mensajes() {
    }

    /** Respuesta tras registrar el comprobante, según lo que se pudo leer (HU-05). */
    public static String comprobanteRegistrado(Comprobante c) {
        String reenvio = c.getReenvioDe() == null ? ""
                : "🔁 Recibí la nueva captura; reemplaza a PG-%06d.\n".formatted(c.getReenvioDe());
        return reenvio + respuestaComprobante(c);
    }

    // --- Agente móvil: verificación del pago con las notificaciones del celular del negocio

    private static final DateTimeFormatter HORA_INGRESO =
            DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-PE")).withZone(TiempoConfig.ZONA_PERU);

    /** Respuesta al comprobante según lo que encontró el celular del negocio. */
    public static String comprobanteRegistrado(Comprobante c, ConciliacionService.Verificacion v) {
        return switch (v) {
            case ConciliacionService.Verificacion.Verificado ver -> pagoVerificado(c, ver.ingreso());
            case ConciliacionService.Verificacion.Pendiente p -> comprobanteRegistrado(c) + "\n\n" + PAGO_PENDIENTE;
            default -> comprobanteRegistrado(c);
        };
    }

    static final String PAGO_PENDIENTE = """
            ⏳ *Este pago todavía no llega al celular del negocio.*
            No entregues el producto aún. Te aviso apenas llegue, o toca *Verificar de nuevo* en un momento.""";

    /** El dinero llegó: lo confirma la notificación del celular del negocio, no la captura del cliente. */
    public static String pagoVerificado(Comprobante c, Ingreso i) {
        String pagador = i.getPagador() == null ? "" : " de *" + i.getPagador() + "*";
        String alerta = c.listaSenales().isEmpty() ? ""
                : "\n\nℹ️ La captura tenía detalles raros, pero lo que vale es que el dinero sí llegó al negocio.";
        return """
                ✅ *Pago verificado* (código %s)
                El celular del negocio recibió *S/ %s* por %s a las %s%s.
                Ya puedes entregar el producto.%s""".formatted(c.codigo(),
                String.format(Locale.US, "%,.2f", i.getMonto()), i.getBilletera().nombre(),
                HORA_INGRESO.format(i.getRecibidoEn()), pagador, alerta);
    }

    /** Aviso al trabajador cuando el pago llega después de enviar la captura. */
    public static String pagoLlego(Comprobante c, Ingreso i) {
        return "🔔 *Ya llegó el pago* del comprobante " + c.codigo() + ".\n" + pagoVerificado(c, i)
                .replaceFirst("✅ \\*Pago verificado\\* \\(código [^)]+\\)\\n", "");
    }

    public static final String VERIFICACION_NO_DISPONIBLE = """
            Ese comprobante no se puede verificar ahora: revisa el código o envía la captura otra vez.""";

    public static final String REPORTE_SOLO_RESPONSABLE = """
            🔒 El reporte de ingresos solo lo puede pedir el responsable del negocio, desde el WhatsApp registrado en el panel.""";

    private static final DateTimeFormatter FECHA_REPORTE =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-PE"));

    /** Reporte de ingresos del día para el responsable del negocio. */
    public static String reporteDiario(ReporteService.ReporteDiario r) {
        var sb = new StringBuilder("📊 *Reporte de ingresos* — ").append(FECHA_REPORTE.format(r.fecha())).append("\n\n");
        if (r.cantidad() == 0) {
            sb.append("No se registraron ingresos de Yape ni Plin en el celular del negocio.\n");
        } else {
            for (var t : r.totales()) {
                if (t.cantidad() > 0) {
                    sb.append("• *").append(t.billetera().nombre()).append("*: ").append(t.cantidad())
                            .append(t.cantidad() == 1 ? " ingreso" : " ingresos").append(" — S/ ")
                            .append(String.format(Locale.US, "%,.2f", t.monto())).append('\n');
                }
            }
            sb.append("💰 *Total: S/ ").append(String.format(Locale.US, "%,.2f", r.monto())).append("* en ")
                    .append(r.cantidad()).append(r.cantidad() == 1 ? " ingreso" : " ingresos").append('\n')
                    .append("✅ Verificados con un comprobante: ").append(r.verificados()).append('\n');
        }
        if (!r.sinVerificar().isEmpty()) {
            sb.append("\n🚩 *Comprobantes sin pago en el celular* (").append(r.sinVerificar().size())
                    .append("). Revísalos: pueden ser capturas falsas o pagos que no llegaron:\n");
            r.sinVerificar().stream().limit(10).forEach(c -> sb.append("• ").append(c.codigo()).append(" — S/ ")
                    .append(String.format(Locale.US, "%,.2f", c.getMonto())).append('\n'));
            if (r.sinVerificar().size() > 10) {
                sb.append("… y ").append(r.sinVerificar().size() - 10).append(" más en el panel.\n");
            }
        }
        return sb.append("\nEl detalle está en el panel, sección *Ingresos*.").toString();
    }

    private static String respuestaComprobante(Comprobante c) {
        boolean alerta = !c.listaSenales().isEmpty();
        if (c.getEstado() == EstadoComprobante.LECTURA_INSUFICIENTE && c.getReenvioDe() != null) {
            return segundaLecturaInsuficiente(c);
        }
        if (c.getEstado() == EstadoComprobante.LECTURA_INSUFICIENTE && datosLeidos(c).isEmpty()) {
            return """
                    ⚠️ No encontré datos de un comprobante en esta imagen (código %s).
                    Si es un comprobante de Yape o Plin, vuelve a enviarlo:
                    %s
                    Si es otra cosa, cuéntame qué necesitas revisar o escribe *ayuda*."""
                    .formatted(c.codigo(), CONSEJOS_CAPTURA);
        }
        return switch (c.getEstado()) {
            case LEIDO -> """
                    %s Recibimos tu comprobante (código %s).
                    %s
                    Esto es lo que se ve en la imagen:
                    %s
                    %sEstos datos se leyeron de la captura; no confirman que el pago exista.

                    %s"""
                    .formatted(alerta ? "⚠️" : "✅", c.codigo(), resultado(nivelDe(c)), datosLeidos(c), bloqueSenales(c),
                            queHacer(c));
            case LECTURA_INSUFICIENTE -> """
                    ⚠️ Recibimos tu comprobante (código %s), pero no pude leer %s.
                    %s
                    %s%s
                    Vuelve a enviarlo:
                    %s

                    %s Escribe *validar* para ver cómo confirmar el pago en la app."""
                    .formatted(c.codigo(), enumerar(c.datosFaltantes()), resultado(nivelDe(c)),
                            datosLeidos(c).isEmpty() ? "" : "Pude leer:\n" + datosLeidos(c) + "\n",
                            bloqueSenales(c), CONSEJOS_CAPTURA, AVISO_CONFIRMACION);
            default -> COMPROBANTE_RECIBIDO.formatted(c.codigo()) + (c.listaSenales().isEmpty() ? "" : "\n" + bloqueSenales(c));
        };
    }

    /**
     * HU-08: la captura reenviada tampoco se lee. No se insiste con más fotos: se pasa a la validación en la app.
     */
    private static String segundaLecturaInsuficiente(Comprobante c) {
        String leido = datosLeidos(c).isEmpty() ? "" : "Pude leer:\n" + datosLeidos(c) + "\n";
        return """
                ⚠️ Esta captura (código %s) tampoco se lee bien: falta %s.
                %sNo hace falta que envíes más capturas. Confirma el pago directamente en la app:

                %s""".formatted(c.codigo(), enumerar(c.datosFaltantes()), leido, guiaComprobante(c));
    }

    /** ["el monto", "la fecha"] → "el monto y la fecha". */
    static String enumerar(List<String> partes) {
        if (partes.isEmpty()) {
            return "algunos datos";
        }
        if (partes.size() == 1) {
            return partes.getFirst();
        }
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.getLast();
    }

    /** HU-06: inconsistencias encontradas. Son señales para revisar, no la conclusión de que hay fraude. */
    static String bloqueSenales(Comprobante c) {
        var senales = c.listaSenales();
        if (senales.isEmpty()) {
            return "";
        }
        var sb = new StringBuilder("🚩 *Señales a revisar:*\n");
        senales.forEach(s -> sb.append("• ").append(s.detalle()).append('\n'));
        return sb.toString();
    }

    /** HU-12: pasos concretos para el trabajador cuando un comprobante tiene señales. */
    static final String ALERTA_COMPROBANTE = """
            🚨 *Qué hacer ahora:*
            1. No entregues el producto todavía: confirma sí o sí el abono en la app.
            2. Si no aparece, dile al cliente con calma que el pago no figura; no aceptes otra captura como prueba.
            3. Si insiste o se pone agresivo, no discutas y avisa al responsable.""";

    /** HU-12: pasos concretos ante un mensaje o enlace sospechoso. */
    static final String ALERTA_CONSULTA = """
            🚨 *Qué hacer ahora:*
            1. No abras el enlace ni respondas el mensaje.
            2. No des claves, códigos ni datos de tarjeta, y no pagues desde ahí.
            3. Si dice ser de una entidad, entra tú mismo a su web oficial o llama a su central.
            4. Si ya ingresaste datos, llama de inmediato a tu banco para bloquear tu cuenta o tarjeta.
            5. Bloquea el número y borra el mensaje.""";

    /** HU-13: cómo confirmar que un pago llegó, cuando el usuario escribe "validar". */
    public static final String GUIA_VALIDACION = """
            🔎 *Cómo confirmar que un pago Yape o Plin es real*
            1. No te guíes por la pantalla del cliente ni por capturas: se pueden editar o reutilizar.
            2. El responsable abre la app del negocio: Yape, o la app del banco donde recibe Plin.
            3. Busca en los movimientos un ingreso con el *mismo monto*, la misma fecha y una hora cercana.
            4. Revisa que el destinatario que muestra la captura sea el negocio o su responsable.
            5. Si el ingreso no aparece, *no entregues el producto* y explica con calma que el pago aún no figura.

            Ojo: un SMS, correo o notificación de "pago recibido" también puede ser falso. Solo vale lo que se ve en los movimientos de la app.
            Cuando quieras, envíame la captura y te digo qué se ve en ella.""";

    /** HU-12 y HU-13: alerta si hay señales y, siempre, la guía para comprobar este pago en particular. */
    private static String queHacer(Comprobante c) {
        return (c.listaSenales().isEmpty() ? "" : ALERTA_COMPROBANTE + "\n\n") + guiaComprobante(c);
    }

    /** HU-13: guía con los datos leídos, para buscar ese ingreso exacto en la app. */
    static String guiaComprobante(Comprobante c) {
        String app = c.getBilletera() == null ? "la app de Yape o del banco donde el negocio recibe Plin"
                : switch (c.getBilletera()) {
                    case YAPE -> "la app de Yape del negocio";
                    case PLIN -> "la app del banco donde el negocio recibe Plin";
                };
        var buscar = new StringBuilder("un ingreso");
        if (c.getMonto() != null) {
            buscar.append(" de *S/ ").append(String.format(Locale.US, "%,.2f", c.getMonto())).append('*');
        }
        if (c.getFechaOperacion() != null) {
            buscar.append(" del ").append(c.getFechaOperacion().format(FECHA));
        }
        if (c.getHoraOperacion() != null) {
            buscar.append(" cerca de las ").append(c.getHoraOperacion().format(HORA));
        }
        var sb = new StringBuilder("🔎 *Cómo confirmar este pago:*\n")
                .append("1. El responsable abre ").append(app).append(" (no la pantalla del cliente).\n")
                .append("2. Busca en los movimientos ").append(buscar).append(".\n");
        int paso = 3;
        if (c.getDestinatario() != null && !c.getDestinatario().isBlank()) {
            sb.append(paso++).append(". Revisa que el destinatario de la captura (").append(c.getDestinatario())
                    .append(") sea el negocio.\n");
        }
        return sb.append(paso).append(". Si el ingreso no aparece, no entregues el producto.").toString();
    }

    private static final String CONSEJO_SEGURIDAD = """
            Mientras tanto: no abras enlaces de ese mensaje, no ingreses claves ni datos de tarjetas y no pagues desde ahí. \
            Si dice ser de una entidad (SUNAT, un banco, Yape), entra tú mismo a su web oficial o llama a su central.""";

    /** HU-03 + HU-09/HU-10/HU-11/HU-14: respuesta al registrar un mensaje, enlace o captura, con su análisis. */
    public static String consultaRegistrada(Consulta c) {
        String encabezado = switch (c.getTipo()) {
            case ENLACE -> "🔗 Recibí tu consulta (código %s).".formatted(c.codigo());
            case MENSAJE -> "📝 Recibí el mensaje (código %s).".formatted(c.codigo());
            case CAPTURA -> "🖼️ La imagen no parece un comprobante de Yape o Plin; la registré como captura de un mensaje (código %s)."
                    .formatted(c.codigo());
        };
        return encabezado + "\n" + analisisConsulta(c);
    }

    /** HU-14: una línea con el resultado estándar, igual para comprobantes y consultas. */
    static String resultado(NivelRiesgo nivel) {
        return "%s *%s*: %s".formatted(nivel.icono(), nivel.etiqueta(), nivel.explicacion());
    }

    private static NivelRiesgo nivelDe(Comprobante c) {
        return Analisis.comprobante(c.getEstado(), c.listaSenales());
    }

    /** Resultado, revisión de cada enlace (HU-09/HU-11), señales del texto (HU-10) y qué hacer. */
    private static String analisisConsulta(Consulta c) {
        var analisis = Analisis.consulta(c.getTexto(), c.listaEnlaces());
        var sb = new StringBuilder(resultado(analisis.nivel())).append('\n');
        if (!analisis.enlaces().isEmpty()) {
            sb.append(analisis.enlaces().size() == 1 ? "\n*Enlace revisado:*\n" : "\n*Enlaces revisados:*\n");
            analisis.enlaces().forEach(e -> sb.append("• ").append(desactivarEnlace(e.enlace())).append('\n')
                    .append("   ").append(veredictoEnlace(e)).append('\n'));
        }
        if (!analisis.senalesTexto().isEmpty()) {
            sb.append("\n🚩 *Señales en el mensaje:*\n");
            analisis.senalesTexto().forEach(s -> sb.append("• ").append(s.detalle()).append('\n'));
        }
        return sb.append('\n').append(consejo(analisis.nivel())).toString();
    }

    private static String veredictoEnlace(EnlaceAnalizado e) {
        return switch (e.clasificacion()) {
            case OFICIAL -> "✅ Web oficial de %s.".formatted(e.entidad());
            case SOSPECHOSO -> "⚠️ " + e.senal().detalle();
            case NO_VERIFICABLE -> "❔ No está entre las webs oficiales que conocemos: no podemos verificar quién está detrás.";
        };
    }

    private static String consejo(NivelRiesgo nivel) {
        return switch (nivel) {
            case BAJO -> "Los enlaces son de webs oficiales. Aun así, no compartas claves ni códigos: "
                    + "ninguna entidad los pide por mensaje.";
            case NO_CONCLUYENTE -> "No encontrar señales no significa que sea seguro. " + CONSEJO_SEGURIDAD;
            case ALTO, MEDIO -> ALERTA_CONSULTA;
        };
    }

    public static final String CODIGO_NO_ENCONTRADO = """
            No encontré ese código entre tus envíos. Revisa que esté bien escrito (por ejemplo, *PG-000012*). Solo puedes consultar los códigos que te envié a ti.""";

    private static final DateTimeFormatter FECHA_HORA_REGISTRO =
            DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm a", Locale.forLanguageTag("es-PE")).withZone(TiempoConfig.ZONA_PERU);

    /** HU-04: estado de un comprobante consultado por su código. */
    public static String estadoComprobante(Comprobante c) {
        String estado = switch (c.getEstado()) {
            case RECIBIDO -> "📥 Recibido. La imagen está guardada, pero no se leyeron sus datos automáticamente.\n"
                    + resultado(nivelDe(c));
            case LEIDO -> "✅ Leído. " + resultado(nivelDe(c)) + "\nEstos son los datos que se ven en la imagen:\n"
                    + datosLeidos(c)
                    + (c.listaSenales().isEmpty() ? "" : "\n" + bloqueSenales(c).stripTrailing());
            case LECTURA_INSUFICIENTE -> "⚠️ Leído a medias: no se ve " + enumerar(c.datosFaltantes())
                    + ". Envía una captura más nítida y completa, o escribe *validar*.\n"
                    + resultado(nivelDe(c));
            case NO_ES_COMPROBANTE -> "🖼️ No era un comprobante; se registró como captura de un mensaje.";
            case ERROR_RECEPCION -> "❌ No se pudo recibir la imagen. Vuelve a enviarla, por favor.";
        };
        return "Comprobante *%s* (enviado el %s)\n%s\n%s".formatted(
                c.codigo(), FECHA_HORA_REGISTRO.format(c.getRecibidoEn()), estado, AVISO_CONFIRMACION);
    }

    /** HU-04: estado de un mensaje, enlace o captura consultado por su código. */
    public static String estadoConsulta(Consulta c) {
        String tipo = switch (c.getTipo()) {
            case ENLACE -> "Enlace";
            case MENSAJE -> "Mensaje";
            case CAPTURA -> "Captura de mensaje";
        };
        return "%s *%s* (enviado el %s)\n%s".formatted(
                tipo, c.codigo(), FECHA_HORA_REGISTRO.format(c.getRecibidoEn()), analisisConsulta(c));
    }

    /** "sunat.com/pago" → "sunat[.]com/pago": así WhatsApp no lo convierte en un enlace que se pueda tocar por error. */
    static String desactivarEnlace(String enlace) {
        return enlace.replaceFirst("(?i)^https?://", "").replace(".", "[.]");
    }

    private static String datosLeidos(Comprobante c) {
        var lineas = new StringBuilder();
        agregar(lineas, "Billetera", c.getBilletera() == null ? null : c.getBilletera().nombre());
        agregar(lineas, "Monto", c.getMonto() == null ? null : "S/ " + String.format(Locale.US, "%,.2f", c.getMonto()));
        agregar(lineas, "Fecha", fechaHora(c));
        agregar(lineas, "Destinatario", c.getDestinatario());
        agregar(lineas, "N.° de operación", c.getNumeroOperacion());
        agregar(lineas, "Código de seguridad", c.getCodigoSeguridad());
        return lineas.toString().stripTrailing();
    }

    private static String fechaHora(Comprobante c) {
        if (c.getFechaOperacion() == null) {
            return null;
        }
        String fecha = c.getFechaOperacion().format(FECHA);
        return c.getHoraOperacion() == null ? fecha : fecha + ", " + c.getHoraOperacion().format(HORA);
    }

    private static void agregar(StringBuilder sb, String etiqueta, String valor) {
        if (valor != null && !valor.isBlank()) {
            sb.append("• ").append(etiqueta).append(": ").append(valor).append('\n');
        }
    }
}
