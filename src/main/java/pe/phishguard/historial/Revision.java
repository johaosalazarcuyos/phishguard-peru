package pe.phishguard.historial;

import pe.phishguard.analisis.NivelRiesgo;

import java.time.Instant;

/**
 * Fila del historial (HU-19): un comprobante o una consulta, con los datos comunes para listarlos juntos.
 *
 * @param nivel nulo en consultas registradas antes del análisis automático (Sprint 2)
 */
public record Revision(Tipo tipo, Long id, String codigo, Instant recibidoEn, String remitente, String telefono,
                       String resumen, NivelRiesgo nivel, String estado) {

    public enum Tipo {
        COMPROBANTE("Comprobante"),
        MENSAJE("Mensaje"),
        ENLACE("Enlace"),
        CAPTURA("Captura");

        private final String etiqueta;

        Tipo(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        public String etiqueta() { return etiqueta; }
    }

    public String url() {
        return (tipo == Tipo.COMPROBANTE ? "/panel/historial/comprobantes/" : "/panel/historial/consultas/") + id;
    }

    /** Solo los 3 últimos dígitos (Ley 29733): el detalle muestra el número completo. */
    public String telefonoEnmascarado() {
        if (telefono == null || telefono.length() < 4) {
            return "—";
        }
        return "•••" + telefono.substring(telefono.length() - 3);
    }
}
