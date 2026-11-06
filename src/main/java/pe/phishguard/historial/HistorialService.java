package pe.phishguard.historial;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.analisis.Analisis;
import pe.phishguard.analisis.Entidades;
import pe.phishguard.analisis.NivelRiesgo;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.consulta.ConsultaRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * E06: historial de revisiones. Une comprobantes y consultas en una sola lista (HU-19) y aplica búsqueda y
 * filtros (HU-20). Trabaja por rango de fechas (máximo un año) porque el volumen de una MYPE es pequeño.
 */
@Service
public class HistorialService {

    public static final int TAMANO_PAGINA = 20;
    static final int DIAS_POR_DEFECTO = 30;
    static final int DIAS_MAXIMOS = 366;

    private final ComprobanteRepository comprobantes;
    private final ConsultaRepository consultas;
    private final Clock clock;

    public HistorialService(ComprobanteRepository comprobantes, ConsultaRepository consultas, Clock clock) {
        this.comprobantes = comprobantes;
        this.consultas = consultas;
        this.clock = clock;
    }

    /**
     * @param texto código (PG-000012), teléfono, nombre, N.° de operación, destinatario, dominio o texto del mensaje
     */
    public record Filtro(String texto, Revision.Tipo tipo, NivelRiesgo nivel, LocalDate desde, LocalDate hasta,
                         int pagina) {
    }

    public record Pagina(List<Revision> elementos, int pagina, int totalPaginas, long total, LocalDate desde,
                         LocalDate hasta) {

        public boolean hayAnterior() { return pagina > 0; }

        public boolean haySiguiente() { return pagina + 1 < totalPaginas; }
    }

    @Transactional(readOnly = true)
    public Pagina buscar(Filtro filtro) {
        LocalDate hoy = LocalDate.now(clock.withZone(TiempoConfig.ZONA_PERU));
        LocalDate hasta = filtro.hasta() != null ? filtro.hasta() : hoy;
        LocalDate desde = filtro.desde() != null ? filtro.desde() : hasta.minusDays(DIAS_POR_DEFECTO);
        if (desde.isAfter(hasta)) {
            LocalDate t = desde;
            desde = hasta;
            hasta = t;
        }
        if (ChronoUnit.DAYS.between(desde, hasta) > DIAS_MAXIMOS) {
            desde = hasta.minusDays(DIAS_MAXIMOS);
        }
        Instant inicio = desde.atStartOfDay(TiempoConfig.ZONA_PERU).toInstant();
        Instant fin = hasta.plusDays(1).atStartOfDay(TiempoConfig.ZONA_PERU).toInstant();

        String buscado = normalizar(filtro.texto());
        List<Revision> todas = Stream.concat(
                        comprobantes.findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDescIdDesc(inicio, fin)
                                .stream()
                                // La captura que no era comprobante se lista como consulta (tipo CAPTURA)
                                .filter(c -> c.getEstado() != EstadoComprobante.NO_ES_COMPROBANTE)
                                .filter(c -> buscado.isEmpty() || coincide(c, buscado))
                                .map(HistorialService::revision),
                        consultas.findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDescIdDesc(inicio, fin)
                                .stream()
                                .filter(c -> buscado.isEmpty() || coincide(c, buscado))
                                .map(HistorialService::revision))
                .filter(r -> filtro.tipo() == null || r.tipo() == filtro.tipo())
                .filter(r -> filtro.nivel() == null || r.nivel() == filtro.nivel())
                .sorted(Comparator.comparing(Revision::recibidoEn).reversed())
                .toList();

        int totalPaginas = Math.max(1, (todas.size() + TAMANO_PAGINA - 1) / TAMANO_PAGINA);
        int pagina = Math.min(Math.max(filtro.pagina(), 0), totalPaginas - 1);
        List<Revision> elementos = todas.subList(pagina * TAMANO_PAGINA,
                Math.min(todas.size(), (pagina + 1) * TAMANO_PAGINA));
        return new Pagina(List.copyOf(elementos), pagina, totalPaginas, todas.size(), desde, hasta);
    }

    /** Resumen del inicio del panel: revisiones y alertas de los últimos 7 días. */
    @Transactional(readOnly = true)
    public Resumen resumen() {
        LocalDate hoy = LocalDate.now(clock.withZone(TiempoConfig.ZONA_PERU));
        Pagina semana = buscar(new Filtro(null, null, null, hoy.minusDays(6), hoy, 0));
        Pagina altas = buscar(new Filtro(null, null, NivelRiesgo.ALTO, hoy.minusDays(6), hoy, 0));
        Pagina medias = buscar(new Filtro(null, null, NivelRiesgo.MEDIO, hoy.minusDays(6), hoy, 0));
        return new Resumen(semana.total(), altas.total(), medias.total(),
                semana.elementos().stream().limit(8).toList());
    }

    public record Resumen(long revisiones, long riesgoAlto, long riesgoMedio, List<Revision> recientes) {
    }

    static Revision revision(Comprobante c) {
        NivelRiesgo nivel = Analisis.comprobante(c.getEstado(), c.listaSenales());
        return new Revision(Revision.Tipo.COMPROBANTE, c.getId(), c.codigo(), c.getRecibidoEn(),
                c.getNombreRemitente(), c.getTelefono(), resumen(c), nivel, estado(c.getEstado()));
    }

    static Revision revision(Consulta c) {
        Revision.Tipo tipo = switch (c.getTipo()) {
            case MENSAJE -> Revision.Tipo.MENSAJE;
            case ENLACE -> Revision.Tipo.ENLACE;
            case CAPTURA -> Revision.Tipo.CAPTURA;
        };
        String texto = c.getTexto() == null || c.getTexto().isBlank()
                ? String.join(" ", c.listaEnlaces()) : c.getTexto();
        return new Revision(tipo, c.getId(), c.codigo(), c.getRecibidoEn(), c.getNombreRemitente(),
                c.getTelefono(), recortar(texto.replaceAll("\\s+", " "), 110), c.getNivelRiesgo(), "Analizado");
    }

    public static String estado(EstadoComprobante estado) {
        return switch (estado) {
            case RECIBIDO -> "Recibido sin lectura";
            case LEIDO -> "Leído";
            case LECTURA_INSUFICIENTE -> "Lectura insuficiente";
            case NO_ES_COMPROBANTE -> "No era comprobante";
            case ERROR_RECEPCION -> "Error de recepción";
        };
    }

    private static String resumen(Comprobante c) {
        var partes = new java.util.ArrayList<String>();
        if (c.getBilletera() != null) {
            partes.add(c.getBilletera().nombre());
        }
        if (c.getMonto() != null) {
            partes.add("S/ " + c.getMonto().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
        }
        if (c.getDestinatario() != null) {
            partes.add("a " + c.getDestinatario());
        }
        if (c.getNumeroOperacion() != null) {
            partes.add("op. " + c.getNumeroOperacion());
        }
        return partes.isEmpty() ? "Sin datos leídos" : String.join(" · ", partes);
    }

    private static boolean coincide(Comprobante c, String buscado) {
        return contiene(buscado, c.codigo(), c.getTelefono(), c.getNombreRemitente(), c.getDestinatario(),
                c.getNumeroOperacion(), c.getLeyenda(), c.getTextoOcr());
    }

    private static boolean coincide(Consulta c, String buscado) {
        return contiene(buscado, c.codigo(), c.getTelefono(), c.getNombreRemitente(), c.getTexto(),
                String.join(" ", c.listaEnlaces()));
    }

    private static boolean contiene(String buscado, String... campos) {
        for (String campo : campos) {
            if (campo != null && normalizar(campo).contains(buscado)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizar(String texto) {
        return texto == null ? "" : Entidades.normalizar(texto.trim());
    }

    private static String recortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
