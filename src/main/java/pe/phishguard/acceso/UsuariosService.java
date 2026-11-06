package pe.phishguard.acceso;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * HU-18: el administrador da de alta a los demás usuarios del panel, cambia su rol, los desactiva o les
 * restablece el acceso. Nadie comparte cuenta: cada persona tiene su contraseña y su propio segundo factor,
 * y la auditoría registra quién hizo cada cosa.
 */
@Service
public class UsuariosService {

    /** Sin caracteres que se confunden al dictarlos (0/O, 1/l/I). */
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final int LARGO_TEMPORAL = 16;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AdministradorRepository repository;
    private final AccesoService accesoService;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;
    private final Clock clock;

    public UsuariosService(AdministradorRepository repository, AccesoService accesoService,
                           PasswordEncoder passwordEncoder, AuditoriaService auditoria, Clock clock) {
        this.repository = repository;
        this.accesoService = accesoService;
        this.passwordEncoder = passwordEncoder;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Usuario recién creado o restablecido, con la contraseña temporal que se muestra una sola vez. */
    public record AccesoTemporal(String usuario, String nombre, String passwordTemporal) {
    }

    public List<Administrador> listar() {
        return repository.findAllByOrderByUsuarioAsc();
    }

    @Transactional
    public AccesoTemporal crear(String usuario, String nombre, String telefono, Rol rol) {
        String nombreLimpio = nombre == null ? "" : nombre.strip();
        if (nombreLimpio.length() < 3 || nombreLimpio.length() > 120) {
            throw new IllegalArgumentException("Escribe el nombre de la persona (de 3 a 120 caracteres).");
        }
        if (rol == null) {
            throw new IllegalArgumentException("Elige un rol.");
        }
        String normalizado = AccesoService.normalizarUsuario(usuario);
        String telefonoNormalizado = normalizarTelefono(telefono);
        String temporal = generarTemporal(normalizado);
        Administrador nuevo = accesoService.crear(normalizado, nombreLimpio, telefonoNormalizado, temporal, rol);
        nuevo.asignarPasswordTemporal(nuevo.getPasswordHash(), Instant.now(clock));
        repository.save(nuevo);
        auditoria.registrar(CategoriaAuditoria.USUARIOS, "USUARIO_CREADO", nuevo.getUsuario(),
                "Rol %s. Al entrar debe cambiar la contraseña temporal y activar su 2FA.".formatted(rol.etiqueta()));
        return new AccesoTemporal(nuevo.getUsuario(), nuevo.getNombre(), temporal);
    }

    /** Para quien olvidó su contraseña sin WhatsApp registrado o perdió el celular con su 2FA. */
    @Transactional
    public AccesoTemporal restablecerAcceso(Long id) {
        Administrador admin = otro(id, "restablecer tu propio acceso (usa «¿Olvidaste tu contraseña?»)");
        String temporal = generarTemporal(admin.getUsuario());
        admin.asignarPasswordTemporal(passwordEncoder.encode(temporal), Instant.now(clock));
        auditoria.registrar(CategoriaAuditoria.USUARIOS, "ACCESO_RESTABLECIDO", admin.getUsuario(),
                "Contraseña temporal nueva y 2FA reiniciado; sus sesiones abiertas se cerraron.");
        return new AccesoTemporal(admin.getUsuario(), admin.getNombre(), temporal);
    }

    @Transactional
    public Administrador cambiarRol(Long id, Rol rol) {
        Administrador admin = otro(id, "cambiar tu propio rol");
        if (rol == null || admin.getRol() == rol) {
            throw new IllegalArgumentException("Elige un rol distinto al actual.");
        }
        exigirOtroAdministradorActivo(admin);
        Rol anterior = admin.getRol();
        admin.cambiarRol(rol, Instant.now(clock));
        auditoria.registrar(CategoriaAuditoria.USUARIOS, "ROL_CAMBIADO", admin.getUsuario(),
                "De %s a %s; sus sesiones abiertas se cerraron.".formatted(anterior.etiqueta(), rol.etiqueta()));
        return admin;
    }

    @Transactional
    public Administrador desactivar(Long id) {
        Administrador admin = otro(id, "desactivar tu propia cuenta");
        if (!admin.isActivo()) {
            throw new IllegalArgumentException("El usuario " + admin.getUsuario() + " ya estaba desactivado.");
        }
        exigirOtroAdministradorActivo(admin);
        admin.desactivar(Instant.now(clock));
        auditoria.registrar(CategoriaAuditoria.USUARIOS, "USUARIO_DESACTIVADO", admin.getUsuario(),
                "Ya no puede entrar; sus sesiones abiertas se cerraron. Su historial se conserva.");
        return admin;
    }

    @Transactional
    public Administrador reactivar(Long id) {
        Administrador admin = buscar(id);
        if (admin.isActivo()) {
            throw new IllegalArgumentException("El usuario " + admin.getUsuario() + " ya estaba activo.");
        }
        admin.reactivar();
        auditoria.registrar(CategoriaAuditoria.USUARIOS, "USUARIO_REACTIVADO", admin.getUsuario(),
                "Puede volver a entrar con su contraseña y su 2FA.");
        return admin;
    }

    @Transactional
    public Administrador desbloquear(Long id) {
        Administrador admin = buscar(id);
        if (!admin.bloqueado(Instant.now(clock))) {
            throw new IllegalArgumentException("El usuario " + admin.getUsuario() + " no está bloqueado.");
        }
        admin.desbloquear();
        auditoria.registrar(CategoriaAuditoria.USUARIOS, "USUARIO_DESBLOQUEADO", admin.getUsuario(),
                "Bloqueo por intentos fallidos levantado antes de tiempo.");
        return admin;
    }

    /** 51 + 9 dígitos, o vacío. Acepta espacios, guiones, «+» y el número sin el 51. */
    static String normalizarTelefono(String telefono) {
        if (telefono == null || telefono.isBlank()) {
            return null;
        }
        String digitos = telefono.replaceAll("[\\s+()-]", "");
        if (digitos.matches("9\\d{8}")) {
            digitos = "51" + digitos;
        }
        if (!digitos.matches("519\\d{8}")) {
            throw new IllegalArgumentException(
                    "El WhatsApp debe ser un celular peruano: 9 dígitos que empiezan con 9 (con o sin el 51).");
        }
        return digitos;
    }

    static String generarTemporal(String usuario) {
        while (true) {
            StringBuilder sb = new StringBuilder(LARGO_TEMPORAL);
            for (int i = 0; i < LARGO_TEMPORAL; i++) {
                sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
            }
            String candidata = sb.toString();
            if (PoliticaContrasena.incumplidos(candidata, usuario).isEmpty()) {
                return candidata;
            }
        }
    }

    private Administrador buscar(Long id) {
        return repository.findById(id).orElseThrow(() -> new IllegalArgumentException("El usuario no existe."));
    }

    private Administrador otro(Long id, String accion) {
        Administrador admin = buscar(id);
        if (admin.getUsuario().equals(AuditoriaService.usuarioActual())) {
            throw new IllegalArgumentException("No puedes " + accion + ".");
        }
        return admin;
    }

    /** Siempre debe quedar al menos un administrador activo, o nadie podría gestionar el panel. */
    private void exigirOtroAdministradorActivo(Administrador afectado) {
        if (afectado.getRol() == Rol.ADMIN && afectado.isActivo()
                && repository.countByRolAndActivoTrue(Rol.ADMIN) <= 1) {
            throw new IllegalArgumentException("Debe quedar al menos un administrador activo.");
        }
    }
}
