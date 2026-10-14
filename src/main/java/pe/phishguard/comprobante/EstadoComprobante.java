package pe.phishguard.comprobante;

public enum EstadoComprobante {
    /** Imagen descargada y guardada; sin lectura (OCR no configurado o fallido). */
    RECIBIDO,
    /** OCR completado con monto, fecha e identificador de la operación (HU-05). */
    LEIDO,
    /** OCR completado, pero faltan datos clave: imagen borrosa, recortada o que no es un comprobante. */
    LECTURA_INSUFICIENTE,
    /** La imagen tiene texto pero no es un comprobante (p. ej., captura de un SMS); se registra como consulta (HU-03). */
    NO_ES_COMPROBANTE,
    /** No se pudo descargar o el archivo no es válido. */
    ERROR_RECEPCION
}
