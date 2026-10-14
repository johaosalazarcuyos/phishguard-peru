package pe.phishguard.lectura;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Textos con la forma en que Vision devuelve los comprobantes; nombres y números son ficticios. */
class ComprobanteParserTest {

    private final ComprobanteParser parser = new ComprobanteParser();

    @Test
    void leeComprobanteYapeEnOrdenVisual() {
        String texto = """
                S/
                yape
                PEDRO
                PAULET
                ¡Yapeaste!
                S/ 1,500
                Rosa Pér*
                12 oct. 2026 | 6:56 p.m.
                CÓDIGO DE SEGURIDAD
                1 5 8
                DATOS DE LA TRANSACCIÓN
                Nro. de celular
                *** *** 853
                Destino
                Yape
                Nro. de operación
                26043158
                """;

        DatosComprobante d = parser.parse(texto);

        assertThat(d.billetera()).isEqualTo(Billetera.YAPE);
        assertThat(d.monto()).isEqualByComparingTo("1500");
        assertThat(d.fecha()).isEqualTo(LocalDate.of(2026, 10, 12));
        assertThat(d.hora()).isEqualTo(LocalTime.of(18, 56));
        assertThat(d.destinatario()).isEqualTo("Rosa Pér*");
        assertThat(d.codigoSeguridad()).isEqualTo("158");
        assertThat(d.numeroOperacion()).isEqualTo("26043158");
        assertThat(d.celularParcial()).isEqualTo("853");
        assertThat(d.esSuficiente()).isTrue();
    }

    @Test
    void leeYapeCuandoElOcrSeparaEtiquetasYValores() {
        String texto = """
                ¡Yapeaste!
                S/
                25.50
                Juan Qui*
                3 ene. 2026 | 10:05 a.m.
                CÓDIGO DE SEGURIDAD
                4
                0
                7
                Nro. de celular
                Destino
                Nro. de operación
                *** *** 120
                Plin
                00918273
                """;

        DatosComprobante d = parser.parse(texto);

        assertThat(d.billetera()).isEqualTo(Billetera.YAPE);
        assertThat(d.monto()).isEqualByComparingTo("25.50");
        assertThat(d.fecha()).isEqualTo(LocalDate.of(2026, 1, 3));
        assertThat(d.hora()).isEqualTo(LocalTime.of(10, 5));
        assertThat(d.destinatario()).isEqualTo("Juan Qui*");
        assertThat(d.codigoSeguridad()).isEqualTo("407");
        assertThat(d.numeroOperacion()).isEqualTo("00918273");
    }

    @Test
    void leeSalidaRealDeOcrSpace() {
        // Texto devuelto por OCR.space (motor 2) para un comprobante ficticio generado para pruebas.
        String texto = """
                yape
                ¡Yapeaste!
                S/ 1,500
                Rosa Pér*
                12 oct. 2026 6:56 p.m.
                CÓDIGO DE SEGURIDAD
                1 5 8
                DATOS DE LA TRANSACCIÓN
                Nro. de celular
                Destino
                Nro. de operación
                *** *** 853
                Yape
                26043158
                """;

        DatosComprobante d = parser.parse(texto);

        assertThat(d.billetera()).isEqualTo(Billetera.YAPE);
        assertThat(d.monto()).isEqualByComparingTo("1500");
        assertThat(d.fecha()).isEqualTo(LocalDate.of(2026, 10, 12));
        assertThat(d.hora()).isEqualTo(LocalTime.of(18, 56));
        assertThat(d.destinatario()).isEqualTo("Rosa Pér*");
        assertThat(d.codigoSeguridad()).isEqualTo("158");
        assertThat(d.numeroOperacion()).isEqualTo("26043158");
        assertThat(d.celularParcial()).isEqualTo("853");
        assertThat(d.esSuficiente()).isTrue();
    }

    @Test
    void leeCodigoDeSeguridadAunqueElOcrLoSepareDeSuEtiqueta() {
        // Salida real de OCR.space para docs/pruebas/casos/04-yape-antiguo.jpg (datos ficticios).
        String texto = """
                yape
                ¡Yapeaste!
                S/ 60
                Pedro Cas*
                8 oct. 2026 | 6:40 p.m.
                CÓDIGO DE SEGURIDAD
                DATOS DE LA TRANSACCIÓN
                Nro. de celular
                Destino
                Nro. de operación
                3 1 8
                *** *** 853
                Yape
                39882858
                """;

        DatosComprobante d = parser.parse(texto);

        assertThat(d.codigoSeguridad()).isEqualTo("318");
        assertThat(d.numeroOperacion()).isEqualTo("39882858");
        assertThat(d.celularParcial()).isEqualTo("853");
    }

    @Test
    void noInventaCodigoDeSeguridadSiNoHayEtiqueta() {
        assertThat(parser.parse("plin\nS/ 80.00\n3 1 8\nNro. de operación: 774512").codigoSeguridad()).isNull();
    }

    @Test
    void leeComprobantePlin() {
        String texto = """
                plin
                ¡Pago exitoso!
                S/ 80.00
                Ana Torres
                Fecha y hora
                05/10/2026 21:14
                Nro. de operación: 774512
                """;

        DatosComprobante d = parser.parse(texto);

        assertThat(d.billetera()).isEqualTo(Billetera.PLIN);
        assertThat(d.monto()).isEqualByComparingTo("80.00");
        assertThat(d.fecha()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(d.hora()).isEqualTo(LocalTime.of(21, 14));
        assertThat(d.destinatario()).isEqualTo("Ana Torres");
        assertThat(d.numeroOperacion()).isEqualTo("774512");
        assertThat(d.esSuficiente()).isTrue();
    }

    @Test
    void imagenSinComprobanteNoEsSuficiente() {
        DatosComprobante d = parser.parse("Feliz cumpleaños\nnos vemos a las 8");

        assertThat(d.monto()).isNull();
        assertThat(d.esSuficiente()).isFalse();
    }

    @Test
    void textoVacioNoFalla() {
        assertThat(parser.parse("").esSuficiente()).isFalse();
        assertThat(parser.parse(null).esSuficiente()).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1,500    | 1500",
            "1,500.50 | 1500.50",
            "25.50    | 25.50",
            "25,5     | 25.5",
            "1.500,50 | 1500.50",
            "12       | 12",
            "10,000   | 10000"})
    void normalizaMontos(String entrada, String esperado) {
        assertThat(ComprobanteParser.normalizarMonto(entrada)).isEqualByComparingTo(new BigDecimal(esperado));
    }
}
