package pe.phishguard.acceso;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param urlBase       dirección pública del panel, para el enlace de recuperación (HU-17)
 * @param adminUsuario  primer administrador: se crea al arrancar solo si aún no hay ninguno
 * @param adminPassword su contraseña inicial (solo en variables de entorno, nunca en el repositorio)
 * @param adminNombre   nombre que se muestra en el panel
 * @param adminTelefono su WhatsApp en formato internacional sin + (51987654321), para recuperar la contraseña
 */
@ConfigurationProperties("phishguard.panel")
public record PanelProperties(
        String urlBase,
        String adminUsuario,
        String adminPassword,
        String adminNombre,
        String adminTelefono) {
}
