package pe.phishguard.lectura;

public enum Billetera {
    YAPE("Yape"),
    PLIN("Plin");

    private final String nombre;

    Billetera(String nombre) {
        this.nombre = nombre;
    }

    public String nombre() {
        return nombre;
    }
}
