package pe.phishguard.acceso;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * E05: autenticación del panel en dos pasos. La contraseña correcta solo da la autoridad
 * {@link #PENDIENTE_2FA}; los permisos del rol se otorgan tras el código TOTP (HU-16).
 */
@Service
public class AccesoService implements UserDetailsService {

    /** Autoridad intermedia: contraseña correcta, falta el segundo factor. */
    public static final String PENDIENTE_2FA = "PENDIENTE_2FA";
    /** HU-18: intentos fallidos (contraseña o código) antes de bloquear la cuenta. */
    static final int MAX_INTENTOS = 5;
    static final Duration BLOQUEO = Duration.ofMinutes(15);

    private final AdministradorRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;
    private final Clock clock;

    public AccesoService(AdministradorRepository repository, PasswordEncoder passwordEncoder,
                         AuditoriaService auditoria, Clock clock) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String usuario) {
        Administrador admin = repository.findByUsuario(normalizarUsuario(usuario))
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));
        return User.withUsername(admin.getUsuario())
                .password(admin.getPasswordHash())
                .authorities(new SimpleGrantedAuthority(PENDIENTE_2FA))
                .disabled(!admin.isActivo())
                .accountLocked(admin.bloqueado(Instant.now(clock)))
                .build();
    }

    public Optional<Administrador> buscar(String usuario) {
        return repository.findByUsuario(normalizarUsuario(usuario));
    }

    /** Contraseña incorrecta: suma un intento y bloquea al llegar al máximo. */
    @Transactional
    public void registrarFalloPassword(String usuario) {
        String normalizado = normalizarUsuario(usuario);
        auditoria.registrarComo(normalizado, CategoriaAuditoria.ACCESO, "LOGIN_FALLIDO", normalizado,
                "Usuario o contraseña incorrectos");
        repository.findByUsuario(normalizado).ifPresent(this::sumarFallo);
    }

    public enum ResultadoCodigo { CORRECTO, INCORRECTO, BLOQUEADO }

    /** HU-16: segundo paso del inicio de sesión. */
    @Transactional
    public ResultadoCodigo verificarCodigo(String usuario, String codigo) {
        Administrador admin = repository.findByUsuario(usuario).orElseThrow();
        Instant ahora = Instant.now(clock);
        if (admin.bloqueado(ahora) || !admin.isActivo() || admin.isDebeCambiarPassword()) {
            return ResultadoCodigo.BLOQUEADO;
        }
        OptionalLong paso = Totp.verificar(admin.getTotpSecreto(), codigo, ahora, admin.getTotpUltimoPaso());
        if (paso.isEmpty()) {
            auditoria.registrarComo(usuario, CategoriaAuditoria.ACCESO, "CODIGO_2FA_FALLIDO", usuario,
                    "Código de verificación incorrecto o ya usado");
            return sumarFallo(admin) ? ResultadoCodigo.BLOQUEADO : ResultadoCodigo.INCORRECTO;
        }
        admin.usarPasoTotp(paso.getAsLong());
        admin.registrarAcceso(ahora);
        auditoria.registrarComo(usuario, CategoriaAuditoria.ACCESO, "LOGIN_EXITOSO", usuario,
                "Contraseña y código de verificación correctos");
        return ResultadoCodigo.CORRECTO;
    }

    /** HU-16: primer inicio de sesión. El secreto solo se guarda si el usuario demuestra que lo registró. */
    @Transactional
    public ResultadoCodigo activarSegundoFactor(String usuario, String secreto, String codigo) {
        Administrador admin = repository.findByUsuario(usuario).orElseThrow();
        Instant ahora = Instant.now(clock);
        if (admin.bloqueado(ahora) || !admin.isActivo() || admin.isDebeCambiarPassword()) {
            return ResultadoCodigo.BLOQUEADO;
        }
        OptionalLong paso = Totp.verificar(secreto, codigo, ahora, null);
        if (paso.isEmpty()) {
            auditoria.registrarComo(usuario, CategoriaAuditoria.ACCESO, "CODIGO_2FA_FALLIDO", usuario,
                    "Código incorrecto al activar el segundo factor");
            return sumarFallo(admin) ? ResultadoCodigo.BLOQUEADO : ResultadoCodigo.INCORRECTO;
        }
        admin.activarTotp(secreto, paso.getAsLong());
        admin.registrarAcceso(ahora);
        auditoria.registrarComo(usuario, CategoriaAuditoria.ACCESO, "2FA_ACTIVADO", usuario,
                "Segundo factor registrado en una aplicación autenticadora");
        return ResultadoCodigo.CORRECTO;
    }

    public List<String> autoridadesDe(String usuario) {
        Rol rol = repository.findByUsuario(usuario).orElseThrow().getRol();
        return List.of(rol.autoridad());
    }

    /** HU-15: alta de un administrador con contraseña validada. */
    @Transactional
    public Administrador crear(String usuario, String nombre, String telefono, String password, Rol rol) {
        String normalizado = normalizarUsuario(usuario);
        if (!normalizado.matches("[a-z0-9._-]{3,40}")) {
            throw new IllegalArgumentException("El usuario debe tener de 3 a 40 letras, números, punto o guion.");
        }
        List<String> errores = PoliticaContrasena.incumplidos(password, normalizado);
        if (!errores.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ", errores));
        }
        if (repository.findByUsuario(normalizado).isPresent()) {
            throw new IllegalArgumentException("Ya existe el usuario " + normalizado);
        }
        return repository.save(new Administrador(normalizado, nombre, telefono, passwordEncoder.encode(password),
                rol, Instant.now(clock)));
    }

    /** HU-17: contraseña nueva por recuperación. Cierra las sesiones que estuvieran abiertas. */
    @Transactional
    public void cambiarPassword(Administrador admin, String nueva) {
        Administrador gestionado = repository.findById(admin.getId()).orElseThrow();
        gestionado.cambiarPassword(passwordEncoder.encode(nueva));
        gestionado.cerrarSesiones(Instant.now(clock));
    }

    /**
     * HU-18: primer ingreso con la contraseña temporal que generó otro administrador.
     *
     * @return los requisitos incumplidos; vacío si se cambió
     */
    @Transactional
    public List<String> reemplazarPasswordTemporal(String usuario, String nueva, String confirmacion) {
        Administrador admin = repository.findByUsuario(usuario).orElseThrow();
        if (!admin.isDebeCambiarPassword()) {
            return List.of();
        }
        if (nueva == null || !nueva.equals(confirmacion)) {
            return List.of("Las contraseñas no coinciden.");
        }
        List<String> errores = PoliticaContrasena.incumplidos(nueva, admin.getUsuario());
        if (!errores.isEmpty()) {
            return errores;
        }
        if (passwordEncoder.matches(nueva, admin.getPasswordHash())) {
            return List.of("Debe ser distinta de la contraseña temporal.");
        }
        admin.cambiarPassword(passwordEncoder.encode(nueva));
        auditoria.registrarComo(usuario, CategoriaAuditoria.ACCESO, "CONTRASENA_TEMPORAL_CAMBIADA", usuario,
                "Reemplazó la contraseña temporal por una propia");
        return List.of();
    }

    private boolean sumarFallo(Administrador admin) {
        boolean bloqueada = admin.registrarFallo(Instant.now(clock), MAX_INTENTOS, BLOQUEO);
        repository.save(admin);
        if (bloqueada) {
            auditoria.registrarComo(admin.getUsuario(), CategoriaAuditoria.ACCESO, "CUENTA_BLOQUEADA",
                    admin.getUsuario(), "%d intentos fallidos: bloqueada por %d minutos"
                            .formatted(MAX_INTENTOS, BLOQUEO.toMinutes()));
        }
        return bloqueada;
    }

    static String normalizarUsuario(String usuario) {
        return usuario == null ? "" : usuario.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
