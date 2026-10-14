package pe.phishguard.whatsapp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.phishguard.config.WhatsAppProperties;
import pe.phishguard.whatsapp.dto.WebhookPayload;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/webhook/whatsapp")
public class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final WhatsAppProperties props;
    private final SignatureVerifier signatureVerifier;
    private final MessageProcessor messageProcessor;
    private final JsonMapper jsonMapper;
    private final boolean logPayloads;

    public WebhookController(WhatsAppProperties props, SignatureVerifier signatureVerifier,
                             MessageProcessor messageProcessor, JsonMapper jsonMapper,
                             @Value("${phishguard.log-payloads:false}") boolean logPayloads) {
        this.props = props;
        this.signatureVerifier = signatureVerifier;
        this.messageProcessor = messageProcessor;
        this.jsonMapper = jsonMapper;
        this.logPayloads = logPayloads;
    }

    /** Verificación que hace Meta al registrar la URL del webhook. */
    @GetMapping
    public ResponseEntity<String> verify(@RequestParam(name = "hub.mode", required = false) String mode,
                                         @RequestParam(name = "hub.verify_token", required = false) String token,
                                         @RequestParam(name = "hub.challenge", required = false) String challenge) {
        if ("subscribe".equals(mode) && props.verifyToken() != null && !props.verifyToken().isBlank()
                && props.verifyToken().equals(token)) {
            log.info("Webhook verificado por Meta");
            return ResponseEntity.ok(challenge);
        }
        log.warn("Intento de verificación del webhook rechazado");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    /**
     * Meta espera un 200 rápido; si tarda, reintenta y duplica mensajes.
     * Por eso el procesamiento real se hace en segundo plano.
     */
    @PostMapping
    public ResponseEntity<Void> receive(@RequestBody byte[] body,
                                        @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature) {
        if (!signatureVerifier.isValid(body, signature)) {
            log.warn("Notificación rechazada: firma inválida");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (logPayloads) {
            log.info("Payload recibido: {}", new String(body, java.nio.charset.StandardCharsets.UTF_8));
        }
        WebhookPayload payload;
        try {
            payload = jsonMapper.readValue(body, WebhookPayload.class);
        } catch (JacksonException e) {
            log.warn("Notificación con JSON inválido: {}", e.getOriginalMessage());
            return ResponseEntity.badRequest().build();
        }
        if (payload.entry() != null) {
            payload.entry().stream()
                    .filter(entry -> entry.changes() != null)
                    .flatMap(entry -> entry.changes().stream())
                    .filter(change -> "messages".equals(change.field()) && change.value() != null)
                    .filter(change -> change.value().messages() != null)
                    .forEach(change -> {
                        String nombre = nombreContacto(change.value());
                        change.value().messages().forEach(message -> messageProcessor.process(message, nombre));
                    });
        }
        return ResponseEntity.ok().build();
    }

    private static String nombreContacto(WebhookPayload.Value value) {
        if (value.contacts() == null || value.contacts().isEmpty() || value.contacts().getFirst().profile() == null) {
            return null;
        }
        return value.contacts().getFirst().profile().name();
    }
}
