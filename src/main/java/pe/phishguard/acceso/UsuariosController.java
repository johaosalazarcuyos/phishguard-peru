package pe.phishguard.acceso;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Function;
import java.util.function.Supplier;

/** HU-18: sección «Usuarios» del panel, solo para administradores. */
@Controller
public class UsuariosController {

    private static final String VOLVER = "redirect:/panel/usuarios";

    private final UsuariosService service;

    public UsuariosController(UsuariosService service) {
        this.service = service;
    }

    public record Formulario(String usuario, String nombre, String telefono, Rol rol) {
    }

    @GetMapping("/panel/usuarios")
    String listar(Model model) {
        model.addAttribute("usuarios", service.listar());
        model.addAttribute("roles", Rol.values());
        model.addAttribute("ahora", java.time.Instant.now());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new Formulario("", "", "", Rol.AUDITOR));
        }
        model.addAttribute("seccion", "usuarios");
        return "panel/usuarios";
    }

    @PostMapping("/panel/usuarios")
    String crear(@RequestParam String usuario, @RequestParam String nombre,
                 @RequestParam(required = false) String telefono, @RequestParam Rol rol,
                 RedirectAttributes redirect) {
        try {
            var creado = service.crear(usuario, nombre, telefono, rol);
            redirect.addFlashAttribute("temporal", creado);
            redirect.addFlashAttribute("exito", "Se creó el usuario %s (%s).".formatted(creado.usuario(), rol.etiqueta()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            redirect.addFlashAttribute("form", new Formulario(usuario, nombre, telefono, rol));
        }
        return VOLVER;
    }

    @PostMapping("/panel/usuarios/{id}/restablecer")
    String restablecer(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            var restablecido = service.restablecerAcceso(id);
            redirect.addFlashAttribute("temporal", restablecido);
            redirect.addFlashAttribute("exito", "Se restableció el acceso de %s.".formatted(restablecido.usuario()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return VOLVER;
    }

    @PostMapping("/panel/usuarios/{id}/rol")
    String cambiarRol(@PathVariable Long id, @RequestParam Rol rol, RedirectAttributes redirect) {
        return accion(redirect, () -> service.cambiarRol(id, rol),
                a -> "Ahora %s es %s.".formatted(a.getUsuario(), a.getRol().etiqueta()));
    }

    @PostMapping("/panel/usuarios/{id}/desactivar")
    String desactivar(@PathVariable Long id, RedirectAttributes redirect) {
        return accion(redirect, () -> service.desactivar(id), a -> "Se desactivó a %s.".formatted(a.getUsuario()));
    }

    @PostMapping("/panel/usuarios/{id}/reactivar")
    String reactivar(@PathVariable Long id, RedirectAttributes redirect) {
        return accion(redirect, () -> service.reactivar(id), a -> "Se reactivó a %s.".formatted(a.getUsuario()));
    }

    @PostMapping("/panel/usuarios/{id}/desbloquear")
    String desbloquear(@PathVariable Long id, RedirectAttributes redirect) {
        return accion(redirect, () -> service.desbloquear(id), a -> "Se desbloqueó a %s.".formatted(a.getUsuario()));
    }

    private static String accion(RedirectAttributes redirect, Supplier<Administrador> cambio,
                                 Function<Administrador, String> mensaje) {
        try {
            redirect.addFlashAttribute("exito", mensaje.apply(cambio.get()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return VOLVER;
    }
}
