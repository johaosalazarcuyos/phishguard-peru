package pe.phishguard.acceso;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

/**
 * HU-18: en cada página del panel comprueba que la cuenta siga activa y que nadie haya cerrado sus sesiones
 * (desactivación, cambio de rol, restablecimiento o contraseña recuperada). Si no, la sesión termina al instante.
 */
class CuentaVigenteFilter extends OncePerRequestFilter {

    /** Atributo de sesión con el momento en que se ingresó la contraseña. */
    static final String INICIO_SESION = "inicioSesion";

    private final AdministradorRepository administradores;

    CuentaVigenteFilter(AdministradorRepository administradores) {
        this.administradores = administradores;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        return !ruta.startsWith("/panel") || ruta.startsWith("/panel/estilos/") || ruta.startsWith("/panel/js/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        HttpSession sesion = request.getSession(false);
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && sesion != null) {
            Instant inicio = (Instant) sesion.getAttribute(INICIO_SESION);
            boolean vigente = administradores.findByUsuario(auth.getName())
                    .map(a -> a.sesionVigente(inicio))
                    .orElse(false);
            if (!vigente) {
                sesion.invalidate();
                SecurityContextHolder.clearContext();
                response.sendRedirect(request.getContextPath() + "/panel/login?cerrada");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
