package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pe.phishguard.acceso.AccesoService;
import pe.phishguard.acceso.SeguridadConfig;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.config.WhatsAppProperties;
import pe.phishguard.whatsapp.dto.WebhookPayload.Message;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WebhookController.class)
// Con la configuración de seguridad real: el webhook debe seguir abierto (sin sesión ni CSRF), protegido por su firma
@Import({SignatureVerifier.class, SeguridadConfig.class})
@EnableConfigurationProperties(WhatsAppProperties.class)
@TestPropertySource(properties = {
        "whatsapp.verify-token=token-prueba",
        "whatsapp.app-secret=secreto-prueba",
        "whatsapp.graph-version=v26.0",
        "whatsapp.verify-signature=true"
})
class WebhookControllerTest {

    private static final String PAYLOAD_IMAGEN = """
            {"object":"whatsapp_business_account","entry":[{"id":"1","changes":[{"field":"messages","value":{
              "messaging_product":"whatsapp",
              "metadata":{"display_phone_number":"15550000000","phone_number_id":"123"},
              "contacts":[{"profile":{"name":"Rosa"},"wa_id":"51987654321"}],
              "messages":[{"from":"51987654321","id":"wamid.ABC","timestamp":"1760425200","type":"image",
                "image":{"mime_type":"image/jpeg","sha256":"x","id":"MEDIA1","caption":"yape mesa 3"}}]}}]}]}
            """;

    private static final String PAYLOAD_ESTADO = """
            {"object":"whatsapp_business_account","entry":[{"id":"1","changes":[{"field":"messages","value":{
              "messaging_product":"whatsapp",
              "statuses":[{"id":"wamid.X","status":"delivered","timestamp":"1760425200","recipient_id":"51987654321"}]}}]}]}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    AccesoService accesoService;

    @MockitoBean
    AuditoriaService auditoriaService;

    @MockitoBean
    pe.phishguard.acceso.AdministradorRepository administradorRepository;

    @MockitoBean
    private MessageProcessor messageProcessor;

    @Test
    void verificaWebhookConTokenCorrecto() throws Exception {
        mvc.perform(get("/webhook/whatsapp")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "token-prueba")
                        .param("hub.challenge", "12345"))
                .andExpect(status().isOk())
                .andExpect(content().string("12345"));
    }

    @Test
    void rechazaVerificacionConTokenIncorrecto() throws Exception {
        mvc.perform(get("/webhook/whatsapp")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "otro")
                        .param("hub.challenge", "12345"))
                .andExpect(status().isForbidden());
    }

    @Test
    void entregaImagenFirmadaAlProcesador() throws Exception {
        mvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Hub-Signature-256", firmar(PAYLOAD_IMAGEN))
                        .content(PAYLOAD_IMAGEN))
                .andExpect(status().isOk());

        verify(messageProcessor).process(argThat((Message m) ->
                "wamid.ABC".equals(m.id()) && "image".equals(m.type()) && "MEDIA1".equals(m.image().id())),
                eq("Rosa"));
    }

    @Test
    void leeIdentificadorDeUsuarioCuandoMetaNoEnviaTelefono() throws Exception {
        // Formato real de Meta (oct. 2026) para un usuario con nombre de usuario: sin "from" ni "wa_id".
        String payload = """
                {"object":"whatsapp_business_account","entry":[{"id":"1","changes":[{"value":{
                  "messaging_product":"whatsapp",
                  "metadata":{"display_phone_number":"15550000000","phone_number_id":"123"},
                  "contacts":[{"profile":{"name":"Rosa","username":"rosa_tienda"},"user_id":"PE.1234567890123456"}],
                  "messages":[{"from_user_id":"PE.1234567890123456","id":"wamid.BSU","timestamp":"1791961052",
                    "text":{"body":"hola"},"type":"text"}]},"field":"messages"}]}]}
                """;

        mvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Hub-Signature-256", firmar(payload))
                        .content(payload))
                .andExpect(status().isOk());

        verify(messageProcessor).process(argThat((Message m) ->
                m.from() == null && "PE.1234567890123456".equals(m.fromUserId())), eq("Rosa"));
    }

    @Test
    void rechazaNotificacionSinFirmaValida() throws Exception {
        mvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Hub-Signature-256", "sha256=" + "0".repeat(64))
                        .content(PAYLOAD_IMAGEN))
                .andExpect(status().isUnauthorized());

        verify(messageProcessor, never()).process(any(), any());
    }

    @Test
    void ignoraNotificacionesDeEstado() throws Exception {
        mvc.perform(post("/webhook/whatsapp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Hub-Signature-256", firmar(PAYLOAD_ESTADO))
                        .content(PAYLOAD_ESTADO))
                .andExpect(status().isOk());

        verify(messageProcessor, never()).process(any(), any());
    }

    private static String firmar(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secreto-prueba".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
