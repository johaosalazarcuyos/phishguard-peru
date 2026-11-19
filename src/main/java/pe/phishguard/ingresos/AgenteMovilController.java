package pe.phishguard.ingresos;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import pe.phishguard.ingresos.IngresoService.NotificacionRecibida;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * API del agente móvil (app Android del negocio). Solo HTTPS en producción.
 * <ul>
 *   <li>{@code POST /api/agente/vincular}: cambia el código del panel por un token.</li>
 *   <li>{@code POST /api/agente/notificaciones}: envía las notificaciones de Yape/Plin (con {@code Authorization: Bearer}).</li>
 *   <li>{@code GET /api/agente/estado}: la app comprueba que su token sigue vigente.</li>
 * </ul>
 */
@RestController
public class AgenteMovilController {

    private final DispositivoService dispositivos;
    private final IngresoService ingresos;

    public AgenteMovilController(DispositivoService dispositivos, IngresoService ingresos) {
        this.dispositivos = dispositivos;
        this.ingresos = ingresos;
    }

    public record SolicitudVinculo(String codigo, String modelo) {
    }

    public record EnvioNotificaciones(List<NotificacionRecibida> notificaciones) {
    }

    @PostMapping("/api/agente/vincular")
    ResponseEntity<Map<String, Object>> vincular(@RequestBody SolicitudVinculo solicitud) {
        return dispositivos.vincular(solicitud.codigo(), solicitud.modelo())
                .<ResponseEntity<Map<String, Object>>>map(token -> ResponseEntity.ok(Map.of("token", token)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "Código inválido o vencido. Genera uno nuevo en el panel.")));
    }

    @PostMapping("/api/agente/notificaciones")
    ResponseEntity<Map<String, Object>> notificaciones(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                                                       String autorizacion,
                                                       @RequestBody EnvioNotificaciones envio) {
        Optional<Dispositivo> d = dispositivos.autenticar(token(autorizacion));
        if (d.isEmpty()) {
            return noAutorizado();
        }
        List<NotificacionRecibida> lista = envio.notificaciones() == null ? List.of() : envio.notificaciones();
        if (lista.size() > IngresoService.MAX_POR_ENVIO) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Máximo " + IngresoService.MAX_POR_ENVIO + " notificaciones por envío."));
        }
        var r = ingresos.registrar(d.get(), lista);
        return ResponseEntity.ok(Map.of("recibidas", r.recibidas(), "ingresos", r.ingresos(),
                "ignoradas", r.ignoradas(), "verificadas", r.verificadas()));
    }

    @GetMapping("/api/agente/estado")
    ResponseEntity<Map<String, Object>> estado(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
                                               String autorizacion) {
        return dispositivos.autenticar(token(autorizacion))
                .<ResponseEntity<Map<String, Object>>>map(d -> ResponseEntity.ok(Map.of("nombre", d.getNombre(), "activo", true)))
                .orElseGet(AgenteMovilController::noAutorizado);
    }

    private static ResponseEntity<Map<String, Object>> noAutorizado() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Este celular no está vinculado o fue desvinculado desde el panel."));
    }

    private static String token(String autorizacion) {
        if (autorizacion == null || !autorizacion.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        return autorizacion.substring(7).strip();
    }
}
