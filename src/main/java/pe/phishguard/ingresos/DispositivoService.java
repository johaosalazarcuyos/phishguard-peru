package pe.phishguard.ingresos;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Vincula los celulares del negocio con el panel. Un administrador genera un código de un solo uso (válido 10 minutos);
 * la app lo cambia por un token propio. El panel nunca muestra ni guarda el token: solo su hash.
 */
@Service
public class DispositivoService {

    static final Duration VIGENCIA_CODIGO = Duration.ofMinutes(10);
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LARGO_CODIGO = 8;
    /** Freno a la fuerza bruta del código: intentos fallidos por minuto en todo el sistema. */
    private static final int MAX_FALLOS_POR_MINUTO = 20;

    private final DispositivoRepository repository;
    private final AuditoriaService auditoria;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Deque<Instant> fallos = new ArrayDeque<>();

    public DispositivoService(DispositivoRepository repository, AuditoriaService auditoria, Clock clock) {
        this.repository = repository;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Código para mostrar una sola vez en el panel, con el formato "ABCD-EFGH". */
    public record NuevoCodigo(Dispositivo dispositivo, String codigo) {
    }

    @Transactional
    public NuevoCodigo crear(String nombre) {
        String limpio = nombre == null ? "" : nombre.strip();
        if (limpio.isEmpty() || limpio.length() > 60) {
            throw new IllegalArgumentException("Escribe un nombre para el celular (máximo 60 caracteres), por ejemplo «Celular de caja».");
        }
        String codigo = generarCodigo();
        Instant ahora = clock.instant();
        Dispositivo d = repository.save(new Dispositivo(limpio, AuditoriaService.usuarioActual() == null
                ? "sistema" : AuditoriaService.usuarioActual(), hash(codigo), ahora.plus(VIGENCIA_CODIGO), ahora));
        auditoria.registrar(CategoriaAuditoria.DISPOSITIVOS, "DISPOSITIVO_CREADO", "dispositivo:" + d.getId(),
                "Celular «%s»: código de vinculación generado (vence en 10 minutos)".formatted(limpio));
        return new NuevoCodigo(d, formatear(codigo));
    }

    /** La app envía el código; si es válido, recibe su token. */
    @Transactional
    public synchronized Optional<String> vincular(String codigo, String modelo) {
        Instant ahora = clock.instant();
        if (demasiadosFallos(ahora)) {
            return Optional.empty();
        }
        String normalizado = codigo == null ? "" : codigo.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        Optional<Dispositivo> d = normalizado.length() == LARGO_CODIGO
                ? repository.findByCodigoHash(hash(normalizado)).filter(x -> x.codigoVigente(ahora))
                : Optional.empty();
        if (d.isEmpty()) {
            fallos.addLast(ahora);
            return Optional.empty();
        }
        String token = generarToken();
        String modeloLimpio = modelo == null ? null : modelo.strip().substring(0, Math.min(80, modelo.strip().length()));
        d.get().vincular(hash(token), modeloLimpio, ahora);
        auditoria.registrarComo("app-movil", CategoriaAuditoria.DISPOSITIVOS, "DISPOSITIVO_VINCULADO",
                "dispositivo:" + d.get().getId(), "Celular «%s» vinculado (%s)".formatted(d.get().getNombre(),
                        modeloLimpio == null ? "modelo no informado" : modeloLimpio));
        return Optional.of(token);
    }

    /** Dispositivo activo dueño del token; actualiza su último contacto. */
    @Transactional
    public Optional<Dispositivo> autenticar(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        Optional<Dispositivo> d = repository.findByTokenHashAndActivoTrue(hash(token.strip()));
        d.ifPresent(x -> x.registrarContacto(clock.instant()));
        return d;
    }

    @Transactional
    public Dispositivo revocar(Long id) {
        Dispositivo d = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El celular no existe."));
        if (!d.isActivo()) {
            throw new IllegalArgumentException("Ese celular ya estaba desvinculado.");
        }
        d.revocar();
        auditoria.registrar(CategoriaAuditoria.DISPOSITIVOS, "DISPOSITIVO_REVOCADO", "dispositivo:" + id,
                "Celular «%s» desvinculado: su token deja de funcionar".formatted(d.getNombre()));
        return d;
    }

    public List<Dispositivo> listar() {
        return repository.findAllByOrderByActivoDescCreadoEnDesc();
    }

    /** ¿Hay al menos un celular vinculado y activo? Sin él, el bot no puede verificar pagos. */
    public boolean hayAgenteActivo() {
        return repository.existsByActivoTrueAndTokenHashNotNull();
    }

    private boolean demasiadosFallos(Instant ahora) {
        while (!fallos.isEmpty() && fallos.peekFirst().isBefore(ahora.minusSeconds(60))) {
            fallos.pollFirst();
        }
        return fallos.size() >= MAX_FALLOS_POR_MINUTO;
    }

    private String generarCodigo() {
        var sb = new StringBuilder(LARGO_CODIGO);
        for (int i = 0; i < LARGO_CODIGO; i++) {
            sb.append(ALFABETO.charAt(random.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    private String generarToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String formatear(String codigo) {
        return codigo.substring(0, 4) + "-" + codigo.substring(4);
    }

    static String hash(String valor) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
