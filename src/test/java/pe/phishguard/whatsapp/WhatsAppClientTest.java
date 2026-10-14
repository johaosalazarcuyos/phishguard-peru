package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import pe.phishguard.config.Reintentos;
import pe.phishguard.config.WhatsAppProperties;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsAppClientTest {

    private static WhatsAppClient cliente(String testRecipients) {
        return new WhatsAppClient(new WhatsAppProperties("v", "s", "t", "123", "v26.0", true, testRecipients),
                new Reintentos(1, Duration.ZERO, d -> { }));
    }

    @Test
    void usaTelefonoCuandoMetaLoEnvia() {
        var request = cliente(null).construirMensajeTexto(new Destinatario("51987654321", "PE.1"), "hola");

        assertThat(request).containsEntry("to", "51987654321").doesNotContainKey("recipient");
    }

    @Test
    void usaRecipientCuandoSoloHayIdentificador() {
        var request = cliente(null).construirMensajeTexto(new Destinatario(null, "PE.1"), "hola");

        assertThat(request).containsEntry("recipient", "PE.1").doesNotContainKey("to");
    }

    @Test
    void usaTelefonoDePruebaAsociadoAlIdentificador() {
        var request = cliente("PE.1=51911111111, PE.2=51922222222")
                .construirMensajeTexto(new Destinatario(null, "PE.2"), "hola");

        assertThat(request).containsEntry("to", "51922222222").doesNotContainKey("recipient");
    }
}
