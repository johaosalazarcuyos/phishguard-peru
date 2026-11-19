package pe.phishguard.ingresos;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.lectura.Billetera;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Reporte de ingresos de un día: lo que llegó por Yape y Plin, y los comprobantes que no se pudieron verificar. */
@Service
public class ReporteService {

    public record TotalBilletera(Billetera billetera, int cantidad, BigDecimal monto) {
    }

    /**
     * @param sinVerificar comprobantes del día con monto que no coinciden con ningún ingreso: posibles pagos falsos
     */
    public record ReporteDiario(LocalDate fecha, List<TotalBilletera> totales, int cantidad, BigDecimal monto,
                                int verificados, List<Ingreso> ingresos, List<Comprobante> sinVerificar) {
    }

    private static final Set<EstadoComprobante> CON_MONTO =
            Set.of(EstadoComprobante.LEIDO, EstadoComprobante.LECTURA_INSUFICIENTE);

    private final IngresoService ingresos;
    private final IngresoRepository ingresoRepository;
    private final ComprobanteRepository comprobantes;

    public ReporteService(IngresoService ingresos, IngresoRepository ingresoRepository,
                          ComprobanteRepository comprobantes) {
        this.ingresos = ingresos;
        this.ingresoRepository = ingresoRepository;
        this.comprobantes = comprobantes;
    }

    @Transactional(readOnly = true)
    public ReporteDiario generar(LocalDate fecha) {
        List<Ingreso> delDia = ingresos.delDia(fecha);
        List<TotalBilletera> totales = Arrays.stream(Billetera.values())
                .map(b -> {
                    var deBilletera = delDia.stream().filter(i -> i.getBilletera() == b).toList();
                    return new TotalBilletera(b, deBilletera.size(), suma(deBilletera));
                })
                .toList();
        int verificados = (int) delDia.stream().filter(Ingreso::estaConciliado).count();

        Instant desde = fecha.atStartOfDay(TiempoConfig.ZONA_PERU).toInstant();
        Instant hasta = fecha.plusDays(1).atStartOfDay(TiempoConfig.ZONA_PERU).toInstant();
        Set<Long> conIngreso = delDia.stream().map(Ingreso::getComprobanteId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        List<Comprobante> sinVerificar = comprobantes
                .findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDescIdDesc(desde, hasta).stream()
                .filter(c -> c.getMonto() != null && CON_MONTO.contains(c.getEstado()))
                .filter(c -> !conIngreso.contains(c.getId()) && ingresoRepository.findByComprobanteId(c.getId()).isEmpty())
                .toList();
        return new ReporteDiario(fecha, totales, delDia.size(), suma(delDia), verificados, delDia, sinVerificar);
    }

    private static BigDecimal suma(List<Ingreso> lista) {
        return lista.stream().map(Ingreso::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
