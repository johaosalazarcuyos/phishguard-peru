package pe.phishguard.auditoria;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AuditoriaService {

    public static final int TAMANO_PAGINA = 30;

    private final AuditoriaRepository repository;
    private final Clock clock;

    public AuditoriaService(AuditoriaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Usa el usuario de la sesión actual. */
    public void registrar(CategoriaAuditoria categoria, String accion, String objetivo, String detalle) {
        registrarComo(usuarioActual(), categoria, accion, objetivo, detalle);
    }

    /**
     * Transacción propia: el evento queda registrado aunque la operación que lo origina falle después
     * (p. ej., un intento de acceso rechazado).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarComo(String usuario, CategoriaAuditoria categoria, String accion, String objetivo,
                              String detalle) {
        repository.save(new Auditoria(Instant.now(clock), usuario == null ? "anónimo" : usuario, categoria, accion,
                objetivo, detalle, ipActual()));
    }

    public Page<Auditoria> listar(CategoriaAuditoria categoria, int pagina) {
        var pageable = PageRequest.of(Math.max(pagina, 0), TAMANO_PAGINA);
        return categoria == null
                ? repository.findAllByOrderByFechaDescIdDesc(pageable)
                : repository.findByCategoriaOrderByFechaDescIdDesc(categoria, pageable);
    }

    public List<Auditoria> deObjetivo(String objetivo) {
        return repository.findByObjetivoOrderByFechaDescIdDesc(objetivo);
    }

    public static String usuarioActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || !auth.isAuthenticated() ? null : auth.getName();
    }

    /** IP del cliente; detrás del proxy de Render llega en X-Forwarded-For (server.forward-headers-strategy). */
    private static String ipActual() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            return request.getRemoteAddr();
        }
        return null;
    }
}
