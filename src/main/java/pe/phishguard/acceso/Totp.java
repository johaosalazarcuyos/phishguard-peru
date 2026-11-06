package pe.phishguard.acceso;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * HU-16: códigos de un solo uso basados en el tiempo (RFC 6238), compatibles con Google Authenticator,
 * Microsoft Authenticator y similares: 6 dígitos, intervalos de 30 s, HMAC-SHA1.
 */
public final class Totp {

    static final int SEGUNDOS_PASO = 30;
    private static final int DIGITOS = 6;
    /** Se acepta el intervalo anterior y el siguiente por desfase del reloj del celular. */
    private static final int TOLERANCIA_PASOS = 1;
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {
    }

    /** Secreto de 160 bits en Base32, como lo piden las aplicaciones autenticadoras. */
    public static String generarSecreto() {
        byte[] bytes = new byte[20];
        RANDOM.nextBytes(bytes);
        return base32(bytes);
    }

    /**
     * @param ultimoPasoUsado intervalo ya aceptado antes (para que un código no se reutilice), o null
     * @return el intervalo del código si es válido
     */
    public static OptionalLong verificar(String secreto, String codigo, Instant ahora, Long ultimoPasoUsado) {
        if (secreto == null || codigo == null) {
            return OptionalLong.empty();
        }
        String limpio = codigo.replace(" ", "").trim();
        if (!limpio.matches("\\d{6}")) {
            return OptionalLong.empty();
        }
        long actual = ahora.getEpochSecond() / SEGUNDOS_PASO;
        byte[] clave = desdeBase32(secreto);
        for (long paso = actual - TOLERANCIA_PASOS; paso <= actual + TOLERANCIA_PASOS; paso++) {
            if (ultimoPasoUsado != null && paso <= ultimoPasoUsado) {
                continue;
            }
            if (iguales(codigo(clave, paso), limpio)) {
                return OptionalLong.of(paso);
            }
        }
        return OptionalLong.empty();
    }

    public static String codigo(String secreto, Instant instante) {
        return codigo(desdeBase32(secreto), instante.getEpochSecond() / SEGUNDOS_PASO);
    }

    /** Enlace que se muestra como código QR para registrar la cuenta en la aplicación autenticadora. */
    public static String uri(String usuario, String secreto) {
        String emisor = "PhishGuard Peru";
        return "otpauth://totp/%s:%s?secret=%s&issuer=%s&digits=%d&period=%d".formatted(
                codificar(emisor), codificar(usuario), secreto, codificar(emisor), DIGITOS, SEGUNDOS_PASO);
    }

    static String codigo(byte[] clave, long paso) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(clave, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(paso).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binario = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            return "%06d".formatted(binario % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Comparación en tiempo constante. */
    private static boolean iguales(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII), b.getBytes(StandardCharsets.US_ASCII));
    }

    static String base32(byte[] datos) {
        var sb = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : datos) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                sb.append(BASE32.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) {
            sb.append(BASE32.charAt((buffer << (5 - bits)) & 31));
        }
        return sb.toString();
    }

    static byte[] desdeBase32(String texto) {
        String limpio = texto.replace(" ", "").replace("=", "").toUpperCase(Locale.ROOT);
        var salida = new ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : limpio.toCharArray()) {
            int valor = BASE32.indexOf(c);
            if (valor < 0) {
                throw new IllegalArgumentException("Secreto TOTP no válido");
            }
            buffer = (buffer << 5) | valor;
            bits += 5;
            if (bits >= 8) {
                salida.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return salida.toByteArray();
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
