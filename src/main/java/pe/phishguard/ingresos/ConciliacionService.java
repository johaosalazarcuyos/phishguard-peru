package pe.phishguard.ingresos;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.config.TiempoConfig;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;

/**
 * Cruza el comprobante que muestra el cliente con los ingresos que vio el celular del negocio.
 * <p>
 * Un comprobante queda <b>verificado</b> si hay un ingreso del mismo monto (y misma billetera, si se leyó) cerca de la
 * hora de la operación, que todavía no haya verificado otro comprobante. Así, la misma captura enviada dos veces
 * no puede verificarse con un solo pago.
 */
@Service
public class ConciliacionService {

    /** Diferencia aceptada entre la hora del comprobante y la llegada de la notificación. */
    static final Duration MARGEN_CON_HORA = Duration.ofMinutes(10);
    /** Sin hora leída: se busca desde un rato antes de que el cliente enviara la captura. */
    static final Duration ANTES_SIN_HORA = Duration.ofMinutes(30);
    static final Duration DESPUES_SIN_HORA = Duration.ofMinutes(5);
    /** Un ingreso que llega tarde se cruza con comprobantes enviados en esta ventana. */
    static final Duration BUSQUEDA_INGRESO_TARDIO = Duration.ofMinutes(60);

    private static final Set<EstadoComprobante> VERIFICABLES =
            Set.of(EstadoComprobante.LEIDO, EstadoComprobante.LECTURA_INSUFICIENTE, EstadoComprobante.RECIBIDO);

    /** Resultado de verificar un comprobante. */
    public sealed interface Verificacion {
        record Verificado(Ingreso ingreso) implements Verificacion { }
        /** Hay agente, pero el pago todavía no aparece en el celular. */
        record Pendiente() implements Verificacion { }
        /** No hay celular vinculado: el bot no puede verificar. */
        record SinAgente() implements Verificacion { }
        /** No se leyó el monto: no hay con qué cruzar. */
        record NoAplica() implements Verificacion { }
    }

    private final IngresoRepository ingresos;
    private final ComprobanteRepository comprobantes;
    private final DispositivoService dispositivos;
    private final Clock clock;

    public ConciliacionService(IngresoRepository ingresos, ComprobanteRepository comprobantes,
                               DispositivoService dispositivos, Clock clock) {
        this.ingresos = ingresos;
        this.comprobantes = comprobantes;
        this.dispositivos = dispositivos;
        this.clock = clock;
    }

    @Transactional
    public Verificacion verificar(Comprobante c) {
        Optional<Ingreso> previo = ingresos.findByComprobanteId(c.getId());
        if (previo.isPresent()) {
            return new Verificacion.Verificado(previo.get());
        }
        if (c.getMonto() == null || !VERIFICABLES.contains(c.getEstado())) {
            return new Verificacion.NoAplica();
        }
        if (!dispositivos.hayAgenteActivo()) {
            return new Verificacion.SinAgente();
        }
        Ventana v = ventana(c);
        Optional<Ingreso> candidato = ingresos
                .findByMontoAndComprobanteIdIsNullAndRecibidoEnBetween(c.getMonto(), v.desde(), v.hasta()).stream()
                .filter(i -> c.getBilletera() == null || c.getBilletera() == i.getBilletera())
                .min(Comparator.comparing(i -> Duration.between(v.referencia(), i.getRecibidoEn()).abs()));
        if (candidato.isEmpty()) {
            return new Verificacion.Pendiente();
        }
        return conciliar(candidato.get(), c)
                ? new Verificacion.Verificado(candidato.get())
                : new Verificacion.Pendiente();
    }

    /**
     * Un ingreso recién llegado busca un comprobante enviado antes que lo esté esperando.
     *
     * @return el comprobante que quedó verificado, si hubo
     */
    @Transactional
    public Optional<Comprobante> conciliarIngresoNuevo(Ingreso ingreso) {
        Instant desde = ingreso.getRecibidoEn().minus(BUSQUEDA_INGRESO_TARDIO);
        Optional<Comprobante> elegido = comprobantes.findByMontoAndRecibidoEnAfterOrderByRecibidoEnDesc(
                        ingreso.getMonto(), desde).stream()
                .filter(c -> VERIFICABLES.contains(c.getEstado()))
                .filter(c -> c.getBilletera() == null || c.getBilletera() == ingreso.getBilletera())
                .filter(c -> ventana(c).contiene(ingreso.getRecibidoEn()))
                .filter(c -> ingresos.findByComprobanteId(c.getId()).isEmpty())
                // El más antiguo primero: el cliente que espera hace más tiempo
                .min(Comparator.comparing(Comprobante::getRecibidoEn));
        return elegido.filter(c -> conciliar(ingreso, c));
    }

    private boolean conciliar(Ingreso ingreso, Comprobante c) {
        try {
            ingreso.conciliar(c.getId(), clock.instant());
            ingresos.saveAndFlush(ingreso);
            return true;
        } catch (DataIntegrityViolationException e) {
            // Otro proceso usó el mismo ingreso o verificó el mismo comprobante al mismo tiempo.
            return false;
        }
    }

    record Ventana(Instant desde, Instant hasta, Instant referencia) {
        boolean contiene(Instant t) {
            return !t.isBefore(desde) && !t.isAfter(hasta);
        }
    }

    /** Con fecha y hora del comprobante: ±10 min. Sin hora: alrededor del momento en que llegó la captura. */
    static Ventana ventana(Comprobante c) {
        if (c.getFechaOperacion() != null && c.getHoraOperacion() != null) {
            Instant t = LocalDateTime.of(c.getFechaOperacion(), c.getHoraOperacion())
                    .atZone(TiempoConfig.ZONA_PERU).toInstant();
            return new Ventana(t.minus(MARGEN_CON_HORA), t.plus(MARGEN_CON_HORA), t);
        }
        Instant r = c.getRecibidoEn();
        return new Ventana(r.minus(ANTES_SIN_HORA), r.plus(DESPUES_SIN_HORA), r);
    }
}
