package pe.phishguard.analisis;

import pe.phishguard.analisis.EnlaceAnalizado.Clasificacion;
import pe.phishguard.analisis.SenalRiesgo.Tipo;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.comprobante.Senal;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * HU-14: convierte las señales de un mensaje o comprobante en un único resultado estándar.
 */
public final class Analisis {

    /** Con tantas señales medias juntas (por ejemplo urgencia + amenaza + "ingrese al enlace"), el patrón es claro. */
    private static final int SENALES_MEDIAS_PARA_ALTO = 3;

    /** Revisión de un mensaje, enlace o captura (HU-09, HU-10, HU-11). */
    public record ResultadoConsulta(NivelRiesgo nivel, List<EnlaceAnalizado> enlaces, List<SenalRiesgo> senalesTexto) { }

    private Analisis() {
    }

    public static ResultadoConsulta consulta(String texto, List<String> enlaces) {
        List<EnlaceAnalizado> analizados = enlaces.stream().map(AnalizadorEnlaces::analizar).toList();
        List<SenalRiesgo> senalesTexto = new ArrayList<>(DetectorIngenieriaSocial.detectar(texto));
        suplantacion(texto, analizados).ifPresent(senalesTexto::addFirst);

        List<SenalRiesgo> todas = new ArrayList<>(senalesTexto);
        analizados.stream().map(EnlaceAnalizado::senal).filter(Objects::nonNull).forEach(todas::add);
        return new ResultadoConsulta(nivel(todas, analizados), analizados, List.copyOf(senalesTexto));
    }

    /** Mismo criterio para comprobantes: las inconsistencias graves (HU-06) son riesgo alto. */
    public static NivelRiesgo comprobante(EstadoComprobante estado, List<Senal> senales) {
        if (senales.stream().anyMatch(Senal::esAlta)) {
            return NivelRiesgo.ALTO;
        }
        if (!senales.isEmpty()) {
            return NivelRiesgo.MEDIO;
        }
        return estado == EstadoComprobante.LEIDO ? NivelRiesgo.BAJO : NivelRiesgo.NO_CONCLUYENTE;
    }

    private static NivelRiesgo nivel(List<SenalRiesgo> senales, List<EnlaceAnalizado> enlaces) {
        if (senales.stream().anyMatch(SenalRiesgo::esAlta)) {
            return NivelRiesgo.ALTO;
        }
        long medias = senales.stream().map(SenalRiesgo::tipo).distinct().count();
        if (medias >= SENALES_MEDIAS_PARA_ALTO) {
            return NivelRiesgo.ALTO;
        }
        if (medias > 0) {
            return NivelRiesgo.MEDIO;
        }
        boolean todosOficiales = !enlaces.isEmpty()
                && enlaces.stream().allMatch(e -> e.clasificacion() == Clasificacion.OFICIAL);
        return todosOficiales ? NivelRiesgo.BAJO : NivelRiesgo.NO_CONCLUYENTE;
    }

    /**
     * "SUNAT le informa… ingrese a pagos-deuda.com": el mensaje dice ser de una entidad, pero el enlace no es suyo.
     * No se repite si algún enlace ya imita a una entidad: eso ya lo explica.
     */
    private static Optional<SenalRiesgo> suplantacion(String texto, List<EnlaceAnalizado> enlaces) {
        boolean yaHayImitacion = enlaces.stream()
                .anyMatch(e -> e.senal() != null && e.senal().tipo() == Tipo.DOMINIO_IMITADO);
        if (yaHayImitacion) {
            return Optional.empty();
        }
        for (var entidad : Entidades.mencionadasEn(texto)) {
            for (var e : enlaces) {
                if (!entidad.esDominioPropio(e.dominio()) && e.clasificacion() != Clasificacion.OFICIAL) {
                    return Optional.of(new SenalRiesgo(Tipo.SUPLANTACION,
                            "Dice ser de %s, pero el enlace no es de su web oficial (%s)."
                                    .formatted(entidad.nombre(), entidad.dominioPrincipal())));
                }
            }
        }
        return Optional.empty();
    }
}
