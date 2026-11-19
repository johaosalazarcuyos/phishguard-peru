package pe.phishguard.whatsapp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.contacto.ContactoRepository;
import pe.phishguard.ingresos.IngresoRepository;
import pe.phishguard.ingresos.IngresoService.IngresoConciliado;
import pe.phishguard.ingresos.ReporteService;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * Mensajes que el bot envía por su cuenta, a partir de lo que registra el agente móvil:
 * <ul>
 *   <li>Cuando llega un pago después de que el trabajador envió la captura, le avisa que ya puede entregar.</li>
 *   <li>Al cierre del día envía el reporte de ingresos a los responsables del negocio.</li>
 * </ul>
 * WhatsApp solo deja escribir libremente dentro de las 24 horas desde el último mensaje del usuario. Fuera de esa
 * ventana el reporte no se envía: queda en el panel y el responsable lo pide escribiendo «reporte».
 */
@Component
public class AvisosIngresos {

    private static final Logger log = LoggerFactory.getLogger(AvisosIngresos.class);
    static final Duration VENTANA_WHATSAPP = Duration.ofHours(24);

    private final ComprobanteRepository comprobantes;
    private final IngresoRepository ingresos;
    private final ReporteService reportes;
    private final Responsables responsables;
    private final ContactoRepository contactos;
    private final WhatsAppClient whatsApp;
    private final Clock clock;

    public AvisosIngresos(ComprobanteRepository comprobantes, IngresoRepository ingresos, ReporteService reportes,
                          Responsables responsables, ContactoRepository contactos, WhatsAppClient whatsApp,
                          Clock clock) {
        this.comprobantes = comprobantes;
        this.ingresos = ingresos;
        this.reportes = reportes;
        this.responsables = responsables;
        this.contactos = contactos;
        this.whatsApp = whatsApp;
        this.clock = clock;
    }

    /** Se ejecuta después de guardar el ingreso, para no avisar de algo que no quedó registrado. */
    @Async
    @TransactionalEventListener
    public void pagoLlego(IngresoConciliado evento) {
        var c = comprobantes.findById(evento.comprobanteId()).orElse(null);
        var i = ingresos.findById(evento.ingresoId()).orElse(null);
        if (c == null || i == null) {
            return;
        }
        var destino = new Destinatario(c.getTelefono(), c.getUserId());
        if (!destino.esValido()) {
            return;
        }
        String texto = Mensajes.pagoLlego(c, i);
        try {
            whatsApp.sendButtons(destino, texto, List.of(Opcion.COMPROBANTE, Opcion.MENU));
        } catch (RuntimeException e) {
            try {
                whatsApp.sendText(destino, texto);
            } catch (RuntimeException e2) {
                log.error("No se pudo avisar a {} que llegó el pago de {}: {}", destino.enmascarado(), c.codigo(),
                        e2.getMessage());
                return;
            }
        }
        log.info("Aviso de pago recibido enviado a {} ({})", destino.enmascarado(), c.codigo());
    }

    /** Reporte de cierre. La hora se configura con REPORTE_CRON (por defecto, 9:00 p. m. hora de Perú). */
    @Scheduled(cron = "${phishguard.reporte.cron:0 0 21 * * *}", zone = "America/Lima")
    public void reporteDeCierre() {
        enviarReporte(LocalDate.now(clock));
    }

    /** @return a cuántos responsables se envió */
    int enviarReporte(LocalDate fecha) {
        List<String> telefonos = responsables.telefonos();
        if (telefonos.isEmpty()) {
            log.info("Reporte de ingresos {}: no hay responsables con WhatsApp registrado en el panel", fecha);
            return 0;
        }
        String texto = Mensajes.reporteDiario(reportes.generar(fecha));
        int enviados = 0;
        for (String telefono : telefonos) {
            boolean enVentana = contactos.findByClave(telefono)
                    .map(ct -> ct.getUltimoContacto().isAfter(clock.instant().minus(VENTANA_WHATSAPP)))
                    .orElse(false);
            var destino = new Destinatario(telefono, null);
            if (!enVentana) {
                log.info("Reporte de ingresos {}: {} no escribió al bot en 24 h; queda en el panel", fecha,
                        destino.enmascarado());
                continue;
            }
            try {
                whatsApp.sendText(destino, texto);
                enviados++;
            } catch (RuntimeException e) {
                log.error("No se pudo enviar el reporte a {}: {}", destino.enmascarado(), e.getMessage());
            }
        }
        log.info("Reporte de ingresos {} enviado a {} de {} responsables", fecha, enviados, telefonos.size());
        return enviados;
    }
}
