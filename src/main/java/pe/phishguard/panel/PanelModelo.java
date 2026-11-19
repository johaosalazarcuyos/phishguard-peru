package pe.phishguard.panel;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import pe.phishguard.acceso.Rol;
import pe.phishguard.acceso.UsuariosController;
import pe.phishguard.historial.HistorialController;
import pe.phishguard.ingresos.IngresosController;
import pe.phishguard.listablanca.ListaBlancaController;

/** Datos comunes a las páginas del panel: quién está conectado y qué puede hacer (HU-18). */
@ControllerAdvice(assignableTypes = {PanelController.class, HistorialController.class, ListaBlancaController.class,
        UsuariosController.class, IngresosController.class})
class PanelModelo {

    @ModelAttribute("usuarioActual")
    String usuarioActual(Authentication auth) {
        return auth == null ? null : auth.getName();
    }

    @ModelAttribute("esAdmin")
    boolean esAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(Rol.ADMIN.autoridad()));
    }

    @ModelAttribute("rolActual")
    String rolActual(Authentication auth) {
        return esAdmin(auth) ? Rol.ADMIN.etiqueta() : Rol.AUDITOR.etiqueta();
    }
}
