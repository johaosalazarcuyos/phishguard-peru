package pe.phishguard.acceso;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** Pantallas de inicio de sesión (HU-15), segundo factor (HU-16) y recuperación (HU-17). */
@Controller
public class AccesoController {

    private static final String SECRETO_PENDIENTE = "totpPendiente";

    private final AccesoService accesoService;
    private final RecuperacionService recuperacionService;
    private final SecurityContextRepository contextRepository;

    public AccesoController(AccesoService accesoService, RecuperacionService recuperacionService,
                            SecurityContextRepository contextRepository) {
        this.accesoService = accesoService;
        this.recuperacionService = recuperacionService;
        this.contextRepository = contextRepository;
    }

    @GetMapping("/")
    String raiz() {
        return "redirect:/panel";
    }

    @GetMapping("/panel/login")
    String login(Authentication auth) {
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().startsWith("ROLE_"))) {
            return "redirect:/panel";
        }
        return "acceso/login";
    }

    // --- HU-16: segundo factor ---

    @GetMapping("/panel/2fa")
    String codigo(Authentication auth) {
        Administrador admin = accesoService.buscar(auth.getName()).orElseThrow();
        if (admin.isDebeCambiarPassword()) {
            return "redirect:/panel/2fa/contrasena";
        }
        return admin.tieneTotp() ? "acceso/codigo" : "redirect:/panel/2fa/activar";
    }

    @PostMapping("/panel/2fa")
    String verificarCodigo(@RequestParam String codigo, Authentication auth, Model model,
                           HttpServletRequest request, HttpServletResponse response) {
        if (debeCambiarPassword(auth)) {
            return "redirect:/panel/2fa/contrasena";
        }
        return resultado(accesoService.verificarCodigo(auth.getName(), codigo), auth, model, "acceso/codigo",
                request, response);
    }

    @GetMapping("/panel/2fa/activar")
    String activar(Authentication auth, HttpSession session, Model model) {
        Administrador admin = accesoService.buscar(auth.getName()).orElseThrow();
        if (admin.tieneTotp() || admin.isDebeCambiarPassword()) {
            return "redirect:/panel/2fa";
        }
        String secreto = (String) session.getAttribute(SECRETO_PENDIENTE);
        if (secreto == null) {
            secreto = Totp.generarSecreto();
            session.setAttribute(SECRETO_PENDIENTE, secreto);
        }
        model.addAttribute("secreto", secreto.replaceAll("(.{4})(?!$)", "$1 "));
        model.addAttribute("uri", Totp.uri(admin.getUsuario(), secreto));
        return "acceso/activar";
    }

    @PostMapping("/panel/2fa/activar")
    String confirmarActivacion(@RequestParam String codigo, Authentication auth, HttpSession session, Model model,
                               HttpServletRequest request, HttpServletResponse response) {
        String secreto = (String) session.getAttribute(SECRETO_PENDIENTE);
        if (secreto == null || debeCambiarPassword(auth)) {
            return "redirect:/panel/2fa/activar";
        }
        var resultado = accesoService.activarSegundoFactor(auth.getName(), secreto, codigo);
        if (resultado == AccesoService.ResultadoCodigo.INCORRECTO) {
            model.addAttribute("secreto", secreto.replaceAll("(.{4})(?!$)", "$1 "));
            model.addAttribute("uri", Totp.uri(auth.getName(), secreto));
        }
        if (resultado == AccesoService.ResultadoCodigo.CORRECTO) {
            session.removeAttribute(SECRETO_PENDIENTE);
        }
        return resultado(resultado, auth, model, "acceso/activar", request, response);
    }

    // --- HU-18: primer ingreso con contraseña temporal (antes de activar el 2FA) ---

    @GetMapping("/panel/2fa/contrasena")
    String contrasenaTemporal(Authentication auth) {
        return debeCambiarPassword(auth) ? "acceso/contrasena-temporal" : "redirect:/panel/2fa";
    }

    @PostMapping("/panel/2fa/contrasena")
    String reemplazarContrasenaTemporal(@RequestParam String password, @RequestParam String confirmacion,
                                        Authentication auth, Model model) {
        List<String> errores = accesoService.reemplazarPasswordTemporal(auth.getName(), password, confirmacion);
        if (!errores.isEmpty()) {
            model.addAttribute("errores", errores);
            return "acceso/contrasena-temporal";
        }
        return "redirect:/panel/2fa";
    }

    private boolean debeCambiarPassword(Authentication auth) {
        return accesoService.buscar(auth.getName()).map(Administrador::isDebeCambiarPassword).orElse(false);
    }

    private String resultado(AccesoService.ResultadoCodigo resultado, Authentication auth, Model model, String vista,
                             HttpServletRequest request, HttpServletResponse response) {
        return switch (resultado) {
            case CORRECTO -> {
                otorgarPermisos(auth, request, response);
                yield "redirect:/panel";
            }
            case INCORRECTO -> {
                model.addAttribute("error", "El código no es correcto o ya se usó. Espera el siguiente e inténtalo.");
                yield vista;
            }
            case BLOQUEADO -> {
                new SecurityContextLogoutHandler().logout(request, response, auth);
                yield "redirect:/panel/login?bloqueado";
            }
        };
    }

    /** Reemplaza la autoridad provisional por la del rol y renueva el id de sesión. */
    private void otorgarPermisos(Authentication auth, HttpServletRequest request, HttpServletResponse response) {
        List<SimpleGrantedAuthority> permisos = accesoService.autoridadesDe(auth.getName()).stream()
                .map(SimpleGrantedAuthority::new).toList();
        var completa = UsernamePasswordAuthenticationToken.authenticated(auth.getPrincipal(), null, permisos);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(completa);
        SecurityContextHolder.setContext(context);
        request.changeSessionId();
        contextRepository.saveContext(context, request, response);
    }

    // --- HU-17: recuperación ---

    @GetMapping("/panel/recuperar")
    String recuperar() {
        return "acceso/recuperar";
    }

    @PostMapping("/panel/recuperar")
    String solicitarRecuperacion(@RequestParam String usuario, Model model) {
        recuperacionService.solicitar(usuario);
        model.addAttribute("enviado", true);
        return "acceso/recuperar";
    }

    @GetMapping("/panel/recuperar/{token}")
    String nuevaContrasena(@PathVariable String token, Model model) {
        model.addAttribute("valido", recuperacionService.vigente(token).isPresent());
        model.addAttribute("token", token);
        return "acceso/nueva-contrasena";
    }

    @PostMapping("/panel/recuperar/{token}")
    String restablecer(@PathVariable String token, @RequestParam String password, @RequestParam String confirmacion,
                       Model model) {
        List<String> errores = recuperacionService.restablecer(token, password, confirmacion);
        if (errores.isEmpty()) {
            return "redirect:/panel/login?recuperado";
        }
        model.addAttribute("valido", recuperacionService.vigente(token).isPresent());
        model.addAttribute("token", token);
        model.addAttribute("errores", errores);
        return "acceso/nueva-contrasena";
    }
}
