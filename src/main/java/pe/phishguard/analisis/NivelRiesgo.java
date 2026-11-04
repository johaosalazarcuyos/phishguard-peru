package pe.phishguard.analisis;

/**
 * HU-14: resultado estándar de toda revisión. Nunca se dice "seguro": a lo más, que no se encontraron señales.
 */
public enum NivelRiesgo {
    ALTO("🔴", "Riesgo alto", "tiene señales claras de engaño."),
    MEDIO("🟠", "Riesgo medio", "hay señales que conviene revisar."),
    BAJO("🟢", "Riesgo bajo", "no encontramos señales de alerta."),
    NO_CONCLUYENTE("⚪", "No concluyente", "no hay datos suficientes para evaluarlo.");

    private final String icono;
    private final String etiqueta;
    private final String explicacion;

    NivelRiesgo(String icono, String etiqueta, String explicacion) {
        this.icono = icono;
        this.etiqueta = etiqueta;
        this.explicacion = explicacion;
    }

    public String icono() { return icono; }
    public String etiqueta() { return etiqueta; }
    public String explicacion() { return explicacion; }
}
