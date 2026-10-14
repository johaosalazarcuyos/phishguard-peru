package pe.phishguard.comprobante;

public enum EstadoComprobante {
    /** Imagen descargada y guardada; pendiente de análisis (HU-05/HU-06). */
    RECIBIDO,
    /** No se pudo descargar o el archivo no es válido. */
    ERROR_RECEPCION
}
