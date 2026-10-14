package pe.phishguard.whatsapp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import pe.phishguard.comprobante.ComprobanteService;
import pe.phishguard.comprobante.ComprobanteService.SolicitudRecepcion;
import pe.phishguard.comprobante.ResultadoRecepcion;
import pe.phishguard.whatsapp.dto.WebhookPayload.Media;
import pe.phishguard.whatsapp.dto.WebhookPayload.Message;

import java.time.Instant;

/**
 * Decide qué hacer con cada mensaje entrante y responde al trabajador.
 */
@Component
public class MessageProcessor {

    private static final Logger log = LoggerFactory.getLogger(MessageProcessor.class);

    private final ComprobanteService comprobanteService;
    private final WhatsAppClient whatsAppClient;

    public MessageProcessor(ComprobanteService comprobanteService, WhatsAppClient whatsAppClient) {
        this.comprobanteService = comprobanteService;
        this.whatsAppClient = whatsAppClient;
    }

    @Async
    public void process(Message message, String nombreRemitente) {
        Destinatario remitente = new Destinatario(message.from(), message.fromUserId());
        log.info("Mensaje {} recibido: tipo={}, remitente={}", message.id(), message.type(), remitente.enmascarado());
        if (!remitente.esValido()) {
            log.warn("Mensaje {} sin teléfono ni identificador de usuario; se ignora", message.id());
            return;
        }
        try {
            Media media = imagenDe(message);
            if (media != null) {
                recibirComprobante(message, media, remitente, nombreRemitente);
            } else if ("text".equals(message.type())) {
                responder(remitente, Mensajes.BIENVENIDA);
            } else {
                responder(remitente, Mensajes.TIPO_NO_SOPORTADO);
            }
        } catch (RuntimeException e) {
            log.error("Error procesando el mensaje {}", message.id(), e);
        }
    }

    private void recibirComprobante(Message message, Media media, Destinatario remitente, String nombreRemitente) {
        var solicitud = new SolicitudRecepcion(message.id(), remitente.telefono(), remitente.userId(), nombreRemitente,
                instante(message.timestamp()), media.id(), media.mimeType(), media.caption());
        ResultadoRecepcion resultado = comprobanteService.recibir(solicitud);
        switch (resultado) {
            case ResultadoRecepcion.Duplicado d -> log.info("Mensaje {} ya procesado; se ignora", message.id());
            case ResultadoRecepcion.Registrado r ->
                    responder(remitente, Mensajes.COMPROBANTE_RECIBIDO.formatted(r.comprobante().codigo()));
            case ResultadoRecepcion.ArchivoInvalido a -> responder(remitente, Mensajes.ARCHIVO_INVALIDO);
            case ResultadoRecepcion.Fallido f -> responder(remitente, Mensajes.ERROR_RECEPCION);
        }
    }

    /** Una imagen puede llegar como "image" o reenviada como documento con tipo image/*. */
    private static Media imagenDe(Message message) {
        if ("image".equals(message.type())) {
            return message.image();
        }
        if ("document".equals(message.type()) && message.document() != null
                && message.document().mimeType() != null && message.document().mimeType().startsWith("image/")) {
            return message.document();
        }
        return null;
    }

    private void responder(Destinatario destinatario, String texto) {
        try {
            whatsAppClient.sendText(destinatario, texto);
            log.info("Respuesta enviada a {}", destinatario.enmascarado());
        } catch (RuntimeException e) {
            log.error("No se pudo responder a {}: {}", destinatario.enmascarado(), e.getMessage());
        }
    }

    private static Instant instante(String epochSeconds) {
        try {
            return Instant.ofEpochSecond(Long.parseLong(epochSeconds));
        } catch (NumberFormatException | NullPointerException e) {
            return Instant.now();
        }
    }
}
