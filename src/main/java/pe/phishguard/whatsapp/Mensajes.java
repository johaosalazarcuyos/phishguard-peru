package pe.phishguard.whatsapp;

import pe.phishguard.analisis.Analisis;
import pe.phishguard.analisis.EnlaceAnalizado;
import pe.phishguard.analisis.NivelRiesgo;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.consulta.Consulta;

import java.time.format.DateTimeFormatter;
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

            *Lo que no hago:*
            • No confirmo que el dinero ingresó: eso solo se ve en la app de Yape o Plin del responsable.
            • No bloqueo pagos ni reviso audios, videos o llamadas.

            Escribe *ayuda* cuando quieras ver este mensaje otra vez.""";

    public static final String CORTESIA = """
            ¡Con gusto! 🙌 Cuando recibas otro comprobante o un mensaje sospechoso, envíamelo.""";

    /** Texto demasiado corto para registrarlo como consulta. */
    public static final String NO_ENTENDIDO = """
            No estoy seguro de qué necesitas. Envíame la *captura del comprobante* Yape o Plin, o escribe *ayuda* para ver lo que puedo hacer.""";

    public static final String COMPROBANTE_RECIBIDO = """
            ✅ Recibimos tu comprobante (código %s).
            Quedó registrado para revisión. No entregues el producto hasta que el responsable confirme el abono en su app de Yape o Plin.""";

    public static final String TIPO_NO_SOPORTADO = """
            Ese tipo de mensaje no lo puedo revisar (audios, videos, stickers, ubicaciones o contactos). Envíame la *captura* del comprobante o el *texto* del mensaje sospechoso, o escribe *ayuda*.""";

    public static final String ARCHIVO_INVALIDO = """
            ⚠️ El archivo no es una imagen válida o pesa más de 5 MB. Envía una captura de pantalla del comprobante.""";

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
        boolean alerta = !c.listaSenales().isEmpty();
        if (c.getEstado() == EstadoComprobante.LECTURA_INSUFICIENTE && datosLeidos(c).isEmpty()) {
            return """
                    ⚠️ No encontré datos de un comprobante en esta imagen (código %s).
                    Si es un comprobante de Yape o Plin, envía una captura más nítida y completa. \
                    Si es otra cosa, cuéntame qué necesitas revisar o escribe *ayuda*."""
                    .formatted(c.codigo());
        }
        return switch (c.getEstado()) {
            case LEIDO -> """
                    %s Recibimos tu comprobante (código %s).
                    %s
                    Esto es lo que se ve en la imagen:
                    %s
                    %sEstos datos se leyeron de la captura; no confirman que el pago exista. %s"""
                    .formatted(alerta ? "⚠️" : "✅", c.codigo(), resultado(nivelDe(c)), datosLeidos(c), bloqueSenales(c),
                            AVISO_CONFIRMACION);
            case LECTURA_INSUFICIENTE -> """
                    ⚠️ Recibimos tu comprobante (código %s), pero no pudimos leer todos sus datos.
                    %s
                    %s%s
                    Si puedes, envía una captura más nítida y completa del comprobante. %s"""
                    .formatted(c.codigo(), resultado(nivelDe(c)), datosLeidos(c).isEmpty() ? "" : "Pudimos leer:\n" + datosLeidos(c) + "\n",
                            bloqueSenales(c), AVISO_CONFIRMACION);
            default -> COMPROBANTE_RECIBIDO.formatted(c.codigo()) + (c.listaSenales().isEmpty() ? "" : "\n" + bloqueSenales(c));
        };
    }

    /** HU-06: inconsistencias encontradas. Son señales para revisar, no la conclusión de que hay fraude. */
    static String bloqueSenales(Comprobante c) {
        var senales = c.listaSenales();
        if (senales.isEmpty()) {
            return "";
        }
        var sb = new StringBuilder("🚩 *Señales a revisar:*\n");
        senales.forEach(s -> sb.append("• ").append(s.detalle()).append('\n'));
        return sb.append("Con estas señales, confirma sí o sí el abono en la app antes de entregar el producto.\n").toString();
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
            default -> CONSEJO_SEGURIDAD;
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
            case LECTURA_INSUFICIENTE -> "⚠️ Leído a medias: faltan datos clave. Envía una captura más nítida y completa.\n"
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
