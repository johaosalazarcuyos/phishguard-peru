package pe.phishguard.analisis;

/**
 * Señal encontrada en un enlace (HU-09) o en el texto de un mensaje (HU-10). Es una pista, no una prueba.
 */
public record SenalRiesgo(Tipo tipo, String detalle) {

    public enum Gravedad { ALTA, MEDIA }

    public enum Tipo {
        DOMINIO_IMITADO(Gravedad.ALTA),
        ENLACE_ENGANOSO(Gravedad.ALTA),
        DIRECCION_IP(Gravedad.ALTA),
        SUPLANTACION(Gravedad.ALTA),
        PIDE_DATOS(Gravedad.ALTA),
        ACORTADOR(Gravedad.MEDIA),
        TERMINACION_INUSUAL(Gravedad.MEDIA),
        URGENCIA(Gravedad.MEDIA),
        AMENAZA(Gravedad.MEDIA),
        PREMIO(Gravedad.MEDIA),
        INVITA_A_ENTRAR(Gravedad.MEDIA);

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
