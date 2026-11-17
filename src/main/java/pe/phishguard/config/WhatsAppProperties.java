package pe.phishguard.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

@ConfigurationProperties("whatsapp")
public record WhatsAppProperties(
        String verifyToken,
        String appSecret,
        String accessToken,
        String phoneNumberId,
        String graphVersion,
        boolean verifySignature,
        String testRecipients,
        String graphHost) {

    /** Por defecto la Graph API de Meta; las pruebas de punta a punta lo apuntan a un simulador local. */
    public String graphBaseUrl() {
        String host = graphHost == null || graphHost.isBlank() ? "https://graph.facebook.com" : graphHost.strip();
        return host.replaceAll("/+$", "") + "/" + graphVersion;
    }

    /**
     * Solo para el número de prueba de Meta: su lista de destinatarios autorizados es por teléfono, y no reconoce
     * a un usuario que llega únicamente con identificador (BSUID). Formato: "PE.123=51987654321,PE.456=51912345678".
     */
    public Map<String, String> testRecipientsMap() {
        if (testRecipients == null || testRecipients.isBlank()) {
            return Map.of();
        }
        return Arrays.stream(testRecipients.split(","))
                .map(String::trim)
                .filter(par -> par.contains("="))
                .map(par -> par.split("=", 2))
                .collect(Collectors.toUnmodifiableMap(p -> p[0].trim(), p -> p[1].trim(), (a, b) -> b));
    }
}
