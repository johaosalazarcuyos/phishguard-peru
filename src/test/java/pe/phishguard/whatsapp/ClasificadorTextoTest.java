package pe.phishguard.whatsapp;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.phishguard.whatsapp.ClasificadorTexto.Intencion;

import static org.assertj.core.api.Assertions.assertThat;

class ClasificadorTextoTest {

    @ParameterizedTest
    @ValueSource(strings = {"hola", "Hola!", "HOLA, buenas", "Buenos días", "buenas noches 🙂", "ayuda",
            "necesito ayuda con un pago", "Menú", "menu", "?", "info"})
    void reconoceSaludosYPedidosDeAyuda(String texto) {
        assertThat(ClasificadorTexto.clasificar(texto)).isEqualTo(Intencion.SALUDO_O_AYUDA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"gracias", "Muchas gracias!!", "ok", "Listo", "👍", "ya", "perfecto, gracias"})
    void reconoceCortesias(String texto) {
        assertThat(ClasificadorTexto.clasificar(texto)).isEqualTo(Intencion.CORTESIA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUNAT: tiene una deuda pendiente, pague aqui", "hola me dijeron que pague en este link urgente hoy mismo",
            "", "   ", "cuanto cuesta"})
    void elRestoEsOtro(String texto) {
        assertThat(ClasificadorTexto.clasificar(texto)).isEqualTo(Intencion.OTRO);
    }
}
