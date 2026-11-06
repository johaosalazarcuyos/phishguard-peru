package pe.phishguard.acceso;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;
import pe.phishguard.whatsapp.Destinatario;
import pe.phishguard.whatsapp.WhatsAppClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * HU-17: recuperación de contraseña con un enlace seguro enviado al WhatsApp registrado del administrador.
 * <ul>
 *   <li>Token aleatorio de 256 bits; en la base solo queda su hash.</li>
 *   <li>Vence a los 15 minutos, sirve una sola vez y anula los enlaces anteriores.</li>
 *   <li>Máximo 3 pedidos por hora y la misma respuesta exista o no el usuario (no revela cuentas).</li>
 *   <li>No desactiva el segundo factor: después hay que iniciar sesión con la nueva contraseña y el código.</li>
 * </ul>
 */
@Service
public class RecuperacionService {

    private static final Logger log = LoggerFactory.getLogger(RecuperacionService.class);
    static final Duration VIGENCIA = Duration.ofMinutes(15);
    static final int MAX_POR_HORA = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AdministradorRepository administradores;
    private final TokenRecuperacionRepository tokens;
    private final AccesoService accesoService;
    private final WhatsAppClient whatsAppClient;
    private final AuditoriaService auditoria;
    private final PanelProperties props;
    private final Clock clock;

    public RecuperacionService(AdministradorRepository administradores, TokenRecuperacionRepository tokens,
                               AccesoService accesoService, WhatsAppClient whatsAppClient,
                               AuditoriaService auditoria, PanelProperties props, Clock clock) {
        this.administradores = administradores;
        this.tokens = tokens;
        this.accesoService = accesoService;
        this.whatsAppClient = whatsAppClient;
        this.auditoria = auditoria;
        this.props = props;
        this.clock = clock;
    }

    /** Siempre termina sin error ni pista para quien lo pide: el resultado solo queda en la auditoría. */
    @Transactional
    public void solicitar(String usuario) {
        String normalizado = AccesoService.normalizarUsuario(usuario);
        Optional<Administrador> encontrado = administradores.findByUsuario(normalizado)
                .filter(Administrador::isActivo);
        if (encontrado.isEmpty() || encontrado.get().getTelefono() == null || encontrado.get().getTelefono().isBlank()) {
            auditoria.registrarComo(normalizado, CategoriaAuditoria.ACCESO, "RECUPERACION_RECHAZADA", normalizado,
                    "Usuario inexistente, inactivo o sin WhatsApp registrado");
            return;
        }
        Administrador admin = encontrado.get();
        Instant ahora = Instant.now(clock);
        if (tokens.countByAdministradorIdAndCreadoEnAfter(admin.getId(), ahora.minus(Duration.ofHours(1)))
                >= MAX_POR_HORA) {
            auditoria.registrarComo(normalizado, CategoriaAuditoria.ACCESO, "RECUPERACION_RECHAZADA", normalizado,
                    "Más de %d pedidos en una hora".formatted(MAX_POR_HORA));
            return;
        }
        tokens.findByAdministradorIdAndUsadoEnIsNull(admin.getId()).forEach(t -> t.usar(ahora));

        String token = nuevoToken();
        tokens.save(new TokenRecuperacion(admin.getId(), hash(token), ahora, ahora.plus(VIGENCIA)));
        String enlace = props.urlBase().replaceAll("/+$", "") + "/panel/recuperar/" + token;
        try {
            whatsAppClient.sendText(new Destinatario(admin.getTelefono(), null), """
                    🔐 *PhishGuard Perú · Panel*
                    Pediste cambiar la contraseña de *%s*. Abre este enlace (vence en %d minutos y sirve una sola vez):
                    %s

                    Si no lo pediste, ignora este mensaje: tu contraseña sigue igual."""
                    .formatted(admin.getUsuario(), VIGENCIA.toMinutes(), enlace));
            auditoria.registrarComo(normalizado, CategoriaAuditoria.ACCESO, "RECUPERACION_SOLICITADA", normalizado,
                    "Enlace enviado al WhatsApp " + new Destinatario(admin.getTelefono(), null).enmascarado());
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el enlace de recuperación de {}", normalizado, e);
            auditoria.registrarComo(normalizado, CategoriaAuditoria.ACCESO, "RECUPERACION_FALLIDA", normalizado,
                    "No se pudo enviar el WhatsApp: " + e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Optional<TokenRecuperacion> vigente(String token) {
        if (token == null || token.length() < 20 || token.length() > 100) {
            return Optional.empty();
        }
        return tokens.findByTokenHash(hash(token)).filter(t -> t.vigente(Instant.now(clock)));
    }

    /** @return los errores de la nueva contraseña; vacío si se cambió */
    @Transactional
    public List<String> restablecer(String token, String nueva, String confirmacion) {
        Optional<TokenRecuperacion> vigente = vigente(token);
        if (vigente.isEmpty()) {
            return List.of("El enlace venció o ya se usó. Pide uno nuevo.");
        }
        Administrador admin = administradores.findById(vigente.get().getAdministradorId()).orElseThrow();
        if (nueva == null || !nueva.equals(confirmacion)) {
            return List.of("Las contraseñas no coinciden.");
        }
        List<String> errores = PoliticaContrasena.incumplidos(nueva, admin.getUsuario());
        if (!errores.isEmpty()) {
            return errores;
        }
        TokenRecuperacion t = tokens.findById(vigente.get().getId()).orElseThrow();
        t.usar(Instant.now(clock));
        accesoService.cambiarPassword(admin, nueva);
        auditoria.registrarComo(admin.getUsuario(), CategoriaAuditoria.ACCESO, "CONTRASENA_RESTABLECIDA",
                admin.getUsuario(), "Contraseña cambiada con un enlace de recuperación");
        return List.of();
    }

    private static String nuevoToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
