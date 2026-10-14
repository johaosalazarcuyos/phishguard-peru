package pe.phishguard.whatsapp;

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

    private Mensajes() {
    }
}
