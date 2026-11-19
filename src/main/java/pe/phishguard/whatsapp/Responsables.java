package pe.phishguard.whatsapp;

import org.springframework.stereotype.Component;
import pe.phishguard.acceso.Administrador;
import pe.phishguard.acceso.AdministradorRepository;
import pe.phishguard.acceso.Rol;

import java.util.List;

/**
 * Responsables del negocio: administradores activos del panel con su WhatsApp registrado. Solo ellos reciben el
 * reporte de ingresos. Se reconocen por el teléfono (51 + 9 dígitos), el mismo formato que envía Meta.
 */
@Component
public class Responsables {

    private final AdministradorRepository administradores;

    public Responsables(AdministradorRepository administradores) {
        this.administradores = administradores;
    }

    public List<String> telefonos() {
        return administradores.findAllByOrderByUsuarioAsc().stream()
                .filter(a -> a.isActivo() && a.getRol() == Rol.ADMIN)
                .map(Administrador::getTelefono)
                .filter(t -> t != null && !t.isBlank())
                .distinct()
                .toList();
    }

    public boolean esResponsable(String telefono) {
        return telefono != null && !telefono.isBlank() && telefonos().contains(telefono);
    }
}
