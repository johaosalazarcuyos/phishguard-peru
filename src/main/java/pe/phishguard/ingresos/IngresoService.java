package pe.phishguard.ingresos;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.config.TiempoConfig;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Registra los ingresos que envía el agente móvil y los cruza con los comprobantes que esperan verificación. */
@Service
public class IngresoService {

    private static final Logger log = LoggerFactory.getLogger(IngresoService.class);

    static final int MAX_POR_ENVIO = 50;
    /** Una notificación con fecha muy desfasada (reloj del celular mal puesto) se registra con la hora de llegada. */
    private static final Duration DESFASE_MAXIMO = Duration.ofDays(2);

    /** Notificación tal como la envía la app. {@code clave} identifica la notificación en el celular. */
    public record NotificacionRecibida(String clave, String paquete, String titulo, String texto, Long publicadoEn) {
    }

    public record Resultado(int recibidas, int ingresos, int ignoradas, int verificadas) {
    }

    /** Se publica cuando un ingreso recién llegado verifica un comprobante que esperaba. */
    public record IngresoConciliado(Long comprobanteId, Long ingresoId) {
    }

    private final IngresoRepository repository;
    private final ConciliacionService conciliacion;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    public IngresoService(IngresoRepository repository, ConciliacionService conciliacion,
                          ApplicationEventPublisher eventos, Clock clock) {
        this.repository = repository;
        this.conciliacion = conciliacion;
        this.eventos = eventos;
        this.clock = clock;
    }

    @Transactional
    public Resultado registrar(Dispositivo dispositivo, List<NotificacionRecibida> notificaciones) {
        if (notificaciones.size() > MAX_POR_ENVIO) {
            throw new IllegalArgumentException("Máximo " + MAX_POR_ENVIO + " notificaciones por envío.");
        }
        int ingresos = 0;
        int verificadas = 0;
        Instant ahora = clock.instant();
        for (NotificacionRecibida n : notificaciones) {
            var detectado = NotificacionParser.reconocer(n.paquete(), recortar(n.titulo(), 200), recortar(n.texto(), 500));
            if (detectado.isEmpty()) {
                continue;
            }
            String huella = DispositivoService.hash(dispositivo.getId() + "|" + n.clave() + "|" + n.publicadoEn()
                    + "|" + n.texto());
            if (repository.existsByHuella(huella)) {
                continue;
            }
            var d = detectado.get();
            Ingreso ingreso;
            try {
                ingreso = repository.saveAndFlush(new Ingreso(dispositivo.getId(), d.billetera(), d.monto(),
                        d.pagador(), momento(n.publicadoEn(), ahora), ahora, recortar(n.paquete(), 120), huella));
            } catch (DataIntegrityViolationException e) {
                continue; // la misma notificación llegó dos veces a la vez
            }
            ingresos++;
            var verificado = conciliacion.conciliarIngresoNuevo(ingreso);
            if (verificado.isPresent()) {
                verificadas++;
                eventos.publishEvent(new IngresoConciliado(verificado.get().getId(), ingreso.getId()));
            }
        }
        log.info("Agente móvil {}: {} notificaciones, {} ingresos, {} comprobantes verificados",
                dispositivo.getId(), notificaciones.size(), ingresos, verificadas);
        return new Resultado(notificaciones.size(), ingresos, notificaciones.size() - ingresos, verificadas);
    }

    public List<Ingreso> delDia(LocalDate fecha) {
        Instant desde = fecha.atStartOfDay(TiempoConfig.ZONA_PERU).toInstant();
        Instant hasta = fecha.plusDays(1).atStartOfDay(TiempoConfig.ZONA_PERU).toInstant();
        return repository.findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDesc(desde, hasta);
    }

    private static Instant momento(Long epochMs, Instant ahora) {
        if (epochMs == null) {
            return ahora;
        }
        Instant t = Instant.ofEpochMilli(epochMs);
        return Duration.between(t, ahora).abs().compareTo(DESFASE_MAXIMO) > 0 ? ahora : t;
    }

    private static String recortar(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
