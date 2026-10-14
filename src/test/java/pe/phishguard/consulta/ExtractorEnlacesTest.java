package pe.phishguard.consulta;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ExtractorEnlacesTest {

    @Test
    void encuentraEnlacesConEsquema() {
        assertThat(ExtractorEnlaces.extraer("SUNAT: regularice su deuda en https://sunat-gob.pe-pagos.com/deuda?id=7."))
                .containsExactly("https://sunat-gob.pe-pagos.com/deuda?id=7");
    }

    @Test
    void encuentraEnlacesSinEsquemaComoEnLosSms() {
        assertThat(ExtractorEnlaces.extraer("Su paquete esta retenido, pague en bit.ly/3xYzAb o en serpost-envios.com/pago"))
                .containsExactly("bit.ly/3xYzAb", "serpost-envios.com/pago");
    }

    @Test
    void encuentraWwwYDominiosPeruanos() {
        assertThat(ExtractorEnlaces.extraer("Ingrese a www.viabcp.com o a yape.com.pe, gracias"))
                .containsExactly("www.viabcp.com", "yape.com.pe");
    }

    @Test
    void noRepiteNiCuentaDosVecesElMismoEnlace() {
        assertThat(ExtractorEnlaces.extraer("https://x-pagos.com/a y otra vez https://x-pagos.com/a"))
                .containsExactly("https://x-pagos.com/a");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Yapeaste S/ 25.50 a las 6:56 p.m.",
            "escribe a soporte@viabcp.com",
            "ok.gracias nos vemos",
            "Nro. de operación 26043158",
            ""})
    void noConfundeOtrosTextosConEnlaces(String texto) {
        assertThat(ExtractorEnlaces.extraer(texto)).isEmpty();
    }
}
