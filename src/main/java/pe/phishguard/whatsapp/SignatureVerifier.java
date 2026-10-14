package pe.phishguard.whatsapp;

import org.springframework.stereotype.Component;
import pe.phishguard.config.WhatsAppProperties;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Valida la cabecera X-Hub-Signature-256 para aceptar solo notificaciones firmadas por Meta.
 */
@Component
public class SignatureVerifier {

    private static final String PREFIX = "sha256=";

    private final WhatsAppProperties props;

    public SignatureVerifier(WhatsAppProperties props) {
        this.props = props;
    }

    public boolean isValid(byte[] body, String signatureHeader) {
        if (!props.verifySignature()) {
            return true;
        }
        if (signatureHeader == null || !signatureHeader.startsWith(PREFIX)
                || props.appSecret() == null || props.appSecret().isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(props.appSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(body);
            byte[] received = HexFormat.of().parseHex(signatureHeader.substring(PREFIX.length()));
            return MessageDigest.isEqual(expected, received);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            return false;
        }
    }
}
