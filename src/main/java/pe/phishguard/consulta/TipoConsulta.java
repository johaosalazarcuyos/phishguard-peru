package pe.phishguard.consulta;

public enum TipoConsulta {
    /** Texto sin enlaces (por ejemplo, un mensaje de un supuesto proveedor). */
    MENSAJE,
    /** Texto que contiene uno o más enlaces. */
    ENLACE,
    /** Imagen que no es un comprobante, sino la captura de un mensaje (SMS, chat, correo). */
    CAPTURA
}
