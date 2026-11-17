package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import pe.phishguard.config.Reintentos;
import pe.phishguard.config.WhatsAppProperties;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WhatsAppClientTest {

    private static WhatsAppClient cliente(String testRecipients) {
        return new WhatsAppClient(new WhatsAppProperties("v", "s", "t", "123", "v26.0", true, testRecipients, null),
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

    @Test
    @SuppressWarnings("unchecked")
    void armaBotonesDeRespuestaRapida() {
        var request = cliente(null).construirMensajeBotones(new Destinatario("51987654321", null), "¿Y ahora?",
                List.of(Opcion.COMPROBANTE, Opcion.MENU));

        assertThat(request).containsEntry("type", "interactive").containsEntry("to", "51987654321");
        var interactive = (Map<String, Object>) request.get("interactive");
        assertThat(interactive).containsEntry("type", "button");
        var botones = (List<Map<String, Object>>) ((Map<String, Object>) interactive.get("action")).get("buttons");
        assertThat(botones).hasSize(2);
        assertThat((Map<String, Object>) botones.getFirst().get("reply"))
                .containsEntry("id", "op_comprobante").containsEntry("title", "📸 Otro comprobante");
    }

    @Test
    @SuppressWarnings("unchecked")
    void armaElMenuDeLista() {
        var request = cliente(null).construirMensajeLista(new Destinatario(null, "PE.1"), "Menú", "Ver opciones",
                Opcion.MENU_PRINCIPAL);

        assertThat(request).containsEntry("recipient", "PE.1");
        var interactive = (Map<String, Object>) request.get("interactive");
        var action = (Map<String, Object>) interactive.get("action");
        assertThat(interactive).containsEntry("type", "list");
        assertThat(action).containsEntry("button", "Ver opciones");
        var filas = (List<Map<String, Object>>) ((List<Map<String, Object>>) action.get("sections")).getFirst().get("rows");
        assertThat(filas).hasSize(Opcion.MENU_PRINCIPAL.size());
    }

    @Test
    void rechazaMasBotonesDeLosQueAdmiteMeta() {
        assertThatThrownBy(() -> cliente(null).construirMensajeBotones(new Destinatario("51987654321", null), "x",
                List.of(Opcion.COMPROBANTE, Opcion.MENSAJE, Opcion.VALIDAR, Opcion.MENU)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void todasLasOpcionesRespetanLosLimitesDeMeta() {
        for (Opcion o : Opcion.values()) {
            assertThat(o.tituloBoton().codePointCount(0, o.tituloBoton().length())).isLessThanOrEqualTo(20);
            var fila = o.comoFila();
            String titulo = (String) fila.get("title");
            String descripcion = (String) fila.get("description");
            assertThat(titulo.codePointCount(0, titulo.length())).isLessThanOrEqualTo(24);
            assertThat(descripcion.codePointCount(0, descripcion.length())).isLessThanOrEqualTo(72);
            assertThat(titulo).doesNotEndWith("…");
            assertThat(o.tituloBoton()).doesNotEndWith("…");
        }
    }

    @Test
    void recortaSinPartirEmojis() {
        assertThat(Opcion.recortar("📸📸📸📸", 3)).isEqualTo("📸📸…");
    }
}
