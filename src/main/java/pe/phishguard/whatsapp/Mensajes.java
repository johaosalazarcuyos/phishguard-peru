package pe.phishguard.whatsapp;

import pe.phishguard.comprobante.Comprobante;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Textos que el asistente envía al trabajador. Nunca deben dar a entender que el pago está confirmado.
 */
public final class Mensajes {

    public static final String BIENVENIDA = """
            Hola, soy PhishGuard Perú 🛡️
            Envíame la captura del comprobante Yape o Plin que te mostró el cliente y la registraré para su revisión.

            Importante: una captura no confirma que el dinero ingresó. El responsable del negocio debe verificarlo en su app.""";

    public static final String COMPROBANTE_RECIBIDO = """
            ✅ Recibimos tu comprobante (código %s).
            Quedó registrado para revisión. No entregues el producto hasta que el responsable confirme el abono en su app de Yape o Plin.""";

    public static final String TIPO_NO_SOPORTADO = """
            Por ahora solo puedo recibir imágenes de comprobantes Yape o Plin (foto o captura de pantalla). Envíala como imagen, por favor.""";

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
