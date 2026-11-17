package pe.phishguard.whatsapp.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Notificación que Meta envía al webhook. Solo se mapean los campos que usa PhishGuard.
 * Referencia: https://developers.facebook.com/docs/whatsapp/cloud-api/webhooks/payload-examples
 * <p>
 * Si el usuario tiene nombre de usuario de WhatsApp, Meta puede omitir el teléfono ({@code from}, {@code wa_id})
 * y enviar solo su identificador por negocio (BSUID) en {@code from_user_id} / {@code user_id}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WebhookPayload(String object, List<Entry> entry) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(String id, List<Change> changes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Change(String field, Value value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Value(
            @JsonProperty("messaging_product") String messagingProduct,
            List<Contact> contacts,
            List<Message> messages) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Contact(
            @JsonProperty("wa_id") String waId,
            @JsonProperty("user_id") String userId,
            Profile profile) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Profile(String name, String username) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(
            String id,
            String from,
            @JsonProperty("from_user_id") String fromUserId,
            String timestamp,
            String type,
            Text text,
            Media image,
            Media document,
            Interactive interactive) {
    }

    /** Respuesta a un botón o a una opción de lista que envió el bot. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Interactive(
            String type,
            @JsonProperty("button_reply") Respuesta buttonReply,
            @JsonProperty("list_reply") Respuesta listReply) {

        /** Id de la opción tocada, sea botón o fila de lista. */
        public String idElegido() {
            if (buttonReply != null) {
                return buttonReply.id();
            }
            return listReply == null ? null : listReply.id();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Respuesta(String id, String title) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Text(String body) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Media(
            String id,
            @JsonProperty("mime_type") String mimeType,
            String sha256,
            String caption,
            String filename) {
    }
}
