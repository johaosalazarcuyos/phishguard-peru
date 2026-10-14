package pe.phishguard.whatsapp;

import pe.phishguard.comprobante.Comprobante;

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

    /** Texto que no se entendió (se reemplaza por el registro de mensajes en HU-03). */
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
        return switch (c.getEstado()) {
            case LEIDO -> """
                    ✅ Recibimos tu comprobante (código %s).
                    Esto es lo que se ve en la imagen:
                    %s
                    Estos datos se leyeron de la captura; no confirman que el pago exista. %s"""
                    .formatted(c.codigo(), datosLeidos(c), AVISO_CONFIRMACION);
            case LECTURA_INSUFICIENTE -> """
                    ⚠️ Recibimos tu comprobante (código %s), pero no pudimos leer todos sus datos.
                    %s
                    Si puedes, envía una captura más nítida y completa del comprobante. %s"""
                    .formatted(c.codigo(), datosLeidos(c).isEmpty() ? "" : "Pudimos leer:\n" + datosLeidos(c) + "\n",
                            AVISO_CONFIRMACION);
            default -> COMPROBANTE_RECIBIDO.formatted(c.codigo());
        };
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
