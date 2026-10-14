package pe.phishguard.whatsapp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import pe.phishguard.config.HttpClientes;
import pe.phishguard.config.Reintentos;
import pe.phishguard.config.WhatsAppProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cliente mínimo de la Cloud API: descarga de archivos y envío de mensajes de texto.
 */
@Component
public class WhatsAppClient {

    private final WhatsAppProperties props;
    private final RestClient restClient;
    private final Map<String, String> testRecipients;
    private final Reintentos reintentos;

    public WhatsAppClient(WhatsAppProperties props, Reintentos reintentos) {
        this.props = props;
        this.reintentos = reintentos;
        this.testRecipients = props.testRecipientsMap();
        this.restClient = HttpClientes.builder()
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.accessToken())
                .build();
    }

    /** Descarga en dos pasos: primero se obtiene la URL temporal y luego el contenido. */
    public DownloadedMedia downloadMedia(String mediaId) {
        return reintentos.ejecutar("Descarga del archivo " + mediaId, () -> {
            MediaInfo info = restClient.get()
                    .uri(props.graphBaseUrl() + "/{id}", mediaId)
                    .retrieve()
                    .body(MediaInfo.class);
            if (info == null || info.url() == null) {
                throw new IllegalStateException("Meta no devolvió la URL del archivo " + mediaId);
            }
            byte[] content = restClient.get()
                    .uri(info.url())
                    .retrieve()
                    .body(byte[].class);
            return new DownloadedMedia(content, info.mimeType(), info.fileSize());
        });
    }

    public void sendText(Destinatario destinatario, String body) {
        reintentos.ejecutar("Envío de respuesta", () -> restClient.post()
                .uri(props.graphBaseUrl() + "/{phoneId}/messages", props.phoneNumberId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(construirMensajeTexto(destinatario, body))
                .retrieve()
                .toBodilessEntity());
    }

    /**
     * Marca el mensaje como leído (doble check azul) y muestra "escribiendo…" mientras se procesa.
     * El indicador desaparece al responder o a los 25 s. Si falla, no afecta la atención.
     */
    public void marcarLeidoYEscribiendo(String messageId) {
        restClient.post()
                .uri(props.graphBaseUrl() + "/{phoneId}/messages", props.phoneNumberId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "messaging_product", "whatsapp",
                        "status", "read",
                        "message_id", messageId,
                        "typing_indicator", Map.of("type", "text")))
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * Con teléfono se usa {@code to}; si el usuario solo tiene BSUID, se usa {@code recipient},
     * salvo que esté en la tabla de destinatarios de prueba (ver {@link WhatsAppProperties#testRecipientsMap()}).
     */
    Map<String, Object> construirMensajeTexto(Destinatario destinatario, String body) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("messaging_product", "whatsapp");
        request.put("recipient_type", "individual");
        String telefono = Destinatario.tieneTexto(destinatario.telefono())
                ? destinatario.telefono()
                : testRecipients.get(destinatario.userId());
        if (Destinatario.tieneTexto(telefono)) {
            request.put("to", telefono);
        } else {
            request.put("recipient", destinatario.userId());
        }
        request.put("type", "text");
        request.put("text", Map.of("preview_url", false, "body", body));
        return request;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MediaInfo(
            String url,
            @JsonProperty("mime_type") String mimeType,
            @JsonProperty("file_size") Long fileSize) {
    }

    public record DownloadedMedia(byte[] content, String mimeType, Long declaredSize) {
    }
}
