package pe.phishguard.comprobante;

/**
 * Inconsistencia detectada en un comprobante (HU-06). Es una señal para revisar, no una prueba de fraude.
 */
public record Senal(Tipo tipo, String detalle) {

    public enum Gravedad { ALTA, MEDIA }

    public enum Tipo {
        OPERACION_REPETIDA(Gravedad.ALTA),
        IMAGEN_REPETIDA(Gravedad.ALTA),
        FECHA_FUTURA(Gravedad.ALTA),
        MONTO_INVALIDO(Gravedad.ALTA),
        COMPROBANTE_ANTIGUO(Gravedad.MEDIA),
        SIN_CODIGO_SEGURIDAD(Gravedad.MEDIA),
        /** HU-07 (experimental): metadatos de un editor de fotos. */
        POSIBLE_EDICION(Gravedad.MEDIA);

        private final Gravedad gravedad;

        Tipo(Gravedad gravedad) {
            this.gravedad = gravedad;
        }

        public Gravedad gravedad() {
            return gravedad;
        }
    }

    public boolean esAlta() {
        return tipo.gravedad() == Gravedad.ALTA;
    }
}
