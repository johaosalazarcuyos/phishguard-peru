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
import java.util.List;
import java.util.Map;

/**
 * Cliente mínimo de la Cloud API: descarga de archivos y envío de mensajes de texto, botones y listas.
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
        enviar("Envío de respuesta", construirMensajeTexto(destinatario, body));
    }

    /** Mensaje con hasta 3 botones de respuesta rápida. */
    public void sendButtons(Destinatario destinatario, String body, List<Opcion> botones) {
        enviar("Envío de botones", construirMensajeBotones(destinatario, body, botones));
    }

    /** Mensaje con un botón que abre una lista de hasta 10 opciones. */
    public void sendList(Destinatario destinatario, String body, String textoBoton, List<Opcion> filas) {
        enviar("Envío de lista", construirMensajeLista(destinatario, body, textoBoton, filas));
    }

    private void enviar(String operacion, Map<String, Object> request) {
        reintentos.ejecutar(operacion, () -> restClient.post()
                .uri(props.graphBaseUrl() + "/{phoneId}/messages", props.phoneNumberId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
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

    Map<String, Object> construirMensajeTexto(Destinatario destinatario, String body) {
        Map<String, Object> request = encabezado(destinatario);
        request.put("type", "text");
        request.put("text", Map.of("preview_url", false, "body", body));
        return request;
    }

    Map<String, Object> construirMensajeBotones(Destinatario destinatario, String body, List<Opcion> botones) {
        return construirMensajeBotonesLibres(destinatario, body,
                botones.stream().map(o -> new Boton(o.id(), o.tituloBoton())).toList());
    }

    /** Botón con id propio (por ejemplo, "Verificar de nuevo" de un comprobante en particular). */
    public record Boton(String id, String titulo) {
    }

    /** Mensaje con botones de id propio. */
    public void sendBotones(Destinatario destinatario, String body, List<Boton> botones) {
        enviar("Envío de botones", construirMensajeBotonesLibres(destinatario, body, botones));
    }

    Map<String, Object> construirMensajeBotonesLibres(Destinatario destinatario, String body, List<Boton> botones) {
        if (botones.isEmpty() || botones.size() > Opcion.MAX_BOTONES) {
            throw new IllegalArgumentException("Un mensaje admite de 1 a 3 botones");
        }
        var lista = botones.stream()
                .map(b -> Map.of("type", "reply", "reply", Map.of("id", b.id(),
                        "title", Opcion.recortar(b.titulo(), Opcion.MAX_TITULO_BOTON))))
                .toList();
        return interactivo(destinatario, Map.of(
                "type", "button",
                "body", Map.of("text", body),
                "action", Map.of("buttons", lista)));
    }

    Map<String, Object> construirMensajeLista(Destinatario destinatario, String body, String textoBoton,
                                              List<Opcion> filas) {
        if (filas.isEmpty() || filas.size() > Opcion.MAX_FILAS) {
            throw new IllegalArgumentException("Una lista admite de 1 a 10 opciones");
        }
        var rows = filas.stream().map(Opcion::comoFila).toList();
        return interactivo(destinatario, Map.of(
                "type", "list",
                "body", Map.of("text", body),
                "action", Map.of("button", Opcion.recortar(textoBoton, Opcion.MAX_TITULO_BOTON),
                        "sections", List.of(Map.of("title", "Opciones", "rows", rows)))));
    }

    private Map<String, Object> interactivo(Destinatario destinatario, Map<String, Object> interactive) {
        Map<String, Object> request = encabezado(destinatario);
        request.put("type", "interactive");
        request.put("interactive", interactive);
        return request;
    }

    /**
     * Con teléfono se usa {@code to}; si el usuario solo tiene BSUID, se usa {@code recipient},
     * salvo que esté en la tabla de destinatarios de prueba (ver {@link WhatsAppProperties#testRecipientsMap()}).
     */
    private Map<String, Object> encabezado(Destinatario destinatario) {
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
