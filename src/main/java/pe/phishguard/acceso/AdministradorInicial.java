package pe.phishguard.acceso;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Crea el primer administrador desde variables de entorno (PANEL_ADMIN_USUARIO, PANEL_ADMIN_PASSWORD…)
 * solo si la tabla está vacía. Después, cambiar esas variables no modifica nada.
 */
@Component
class AdministradorInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdministradorInicial.class);

    private final AdministradorRepository repository;
    private final AccesoService accesoService;
    private final PanelProperties props;

    AdministradorInicial(AdministradorRepository repository, AccesoService accesoService, PanelProperties props) {
        this.repository = repository;
        this.accesoService = accesoService;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        if (vacio(props.adminUsuario()) || vacio(props.adminPassword())) {
            log.warn("El panel no tiene administradores: define PANEL_ADMIN_USUARIO y PANEL_ADMIN_PASSWORD.");
            return;
        }
        try {
            Administrador admin = accesoService.crear(props.adminUsuario(),
                    vacio(props.adminNombre()) ? props.adminUsuario() : props.adminNombre(),
                    vacio(props.adminTelefono()) ? null : props.adminTelefono().replace("+", "").trim(),
                    props.adminPassword(), Rol.ADMIN);
            log.info("Administrador inicial del panel creado: {}", admin.getUsuario());
        } catch (IllegalArgumentException e) {
            log.error("No se creó el administrador inicial: {}", e.getMessage());
        }
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }
}
