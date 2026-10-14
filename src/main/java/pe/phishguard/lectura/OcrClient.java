package pe.phishguard.lectura;

/**
 * Motor de OCR. Se elige con {@code phishguard.ocr.proveedor} para poder cambiar de servicio sin tocar el código.
 */
public interface OcrClient {

    /** Nombre usado en {@code phishguard.ocr.proveedor}. */
    String nombre();

    boolean estaConfigurado();

    /** Devuelve el texto completo detectado, o cadena vacía si la imagen no tiene texto. */
    String detectarTexto(byte[] imagen, String mimeType);
}
