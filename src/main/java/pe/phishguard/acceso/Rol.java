package pe.phishguard.acceso;

/** HU-18: permisos del panel. */
public enum Rol {
    /** Todo: historial, auditoría y cambios en la lista blanca. */
    ADMIN("Administrador"),
    /** Solo lectura: historial, lista blanca y auditoría, sin modificar nada. */
    AUDITOR("Auditor");

    private final String etiqueta;

    Rol(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() { return etiqueta; }

    public String autoridad() { return "ROLE_" + name(); }
}
