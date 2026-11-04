package pe.phishguard.analisis;

/**
 * Resultado de revisar un enlace (HU-09 y HU-11).
 *
 * @param entidad nombre de la entidad dueña del dominio, solo si es {@link Clasificacion#OFICIAL}
 * @param senal   motivo de sospecha, solo si es {@link Clasificacion#SOSPECHOSO}
 */
public record EnlaceAnalizado(String enlace, String dominio, Clasificacion clasificacion, String entidad,
                              SenalRiesgo senal) {

    public enum Clasificacion {
        /** Dominio de una entidad del catálogo oficial. */
        OFICIAL,
        /** Imita a una entidad, oculta su destino o usa una terminación inusual. */
        SOSPECHOSO,
        /** HU-11: no está en el catálogo ni tiene señales; no se puede saber quién está detrás. */
        NO_VERIFICABLE
    }
}
