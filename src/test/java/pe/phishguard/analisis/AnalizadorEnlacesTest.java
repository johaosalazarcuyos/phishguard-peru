package pe.phishguard.analisis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pe.phishguard.analisis.EnlaceAnalizado.Clasificacion;
import pe.phishguard.analisis.SenalRiesgo.Tipo;

import static org.assertj.core.api.Assertions.assertThat;

class AnalizadorEnlacesTest {

    @ParameterizedTest
    @CsvSource({
            "https://www.sunat.gob.pe/ol-ti-itmrconsruc, SUNAT",
            "e-menu.sunat.gob.pe, SUNAT",
            "www.viabcp.com, BCP",
            "https://interbank.pe/promociones, Interbank",
            "yape.com.pe, Yape",
            "reniec.gob.pe, RENIEC",
            "https://www.gob.pe/mtc, el Estado peruano"
    })
    void reconoceLosDominiosOficiales(String enlace, String entidad) {
        EnlaceAnalizado e = AnalizadorEnlaces.analizar(enlace);

        assertThat(e.clasificacion()).isEqualTo(Clasificacion.OFICIAL);
        assertThat(e.entidad()).isEqualTo(entidad);
        assertThat(e.senal()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "sunat-pagos.com/deuda | Menciona a SUNAT",
            "https://sunat-gob.pe-pagos.com/deuda?id=7 | Menciona a SUNAT",
            "viabcp.com.verificar-cuenta.xyz | Menciona a BCP",
            "1nterbank-seguro.com | Menciona a Interbank",
            "yape-validacion.online | Menciona a Yape",
            "sunnat.com/pago | Se parece a SUNAT",
            "consultas-gob.pe.tramites.com | Simula una dirección del Estado"
    })
    void detectaImitacionesDeEntidades(String enlace, String detalle) {
        EnlaceAnalizado e = AnalizadorEnlaces.analizar(enlace);

        assertThat(e.clasificacion()).isEqualTo(Clasificacion.SOSPECHOSO);
        assertThat(e.senal().tipo()).isEqualTo(Tipo.DOMINIO_IMITADO);
        assertThat(e.senal().detalle()).startsWith(detalle);
    }

    @Test
    void elArrobaEscondeElDestinoReal() {
        EnlaceAnalizado e = AnalizadorEnlaces.analizar("https://www.sunat.gob.pe@pagos-rapidos.com/deuda");

        assertThat(e.clasificacion()).isEqualTo(Clasificacion.SOSPECHOSO);
        assertThat(e.dominio()).isEqualTo("pagos-rapidos.com");
        assertThat(e.senal().tipo()).isEqualTo(Tipo.ENLACE_ENGANOSO);
        assertThat(e.senal().detalle()).contains("pagos-rapidos.com");
    }

    @Test
    void unaDireccionIpEsSospechosa() {
        assertThat(AnalizadorEnlaces.analizar("http://181.65.12.9:8080/login").senal().tipo())
                .isEqualTo(Tipo.DIRECCION_IP);
    }

    @Test
    void lasLetrasDeOtrosAlfabetosSonSospechosas() {
        assertThat(AnalizadorEnlaces.analizar("https://xn--ype-5la.com").senal().tipo())
                .isEqualTo(Tipo.ENLACE_ENGANOSO);
    }

    @Test
    void unAcortadorOcultaElDestino() {
        EnlaceAnalizado e = AnalizadorEnlaces.analizar("bit.ly/3xYzAb");

        assertThat(e.clasificacion()).isEqualTo(Clasificacion.SOSPECHOSO);
        assertThat(e.senal().tipo()).isEqualTo(Tipo.ACORTADOR);
    }

    @Test
    void unaTerminacionInusualEsUnaSenalMedia() {
        EnlaceAnalizado e = AnalizadorEnlaces.analizar("https://premios-del-mes.xyz/ganaste");

        assertThat(e.senal().tipo()).isEqualTo(Tipo.TERMINACION_INUSUAL);
        assertThat(e.senal().esAlta()).isFalse();
        assertThat(e.senal().detalle()).contains(".xyz");
    }

    @Test
    void unSitioDesconocidoNoSeDaPorSeguroSinoPorNoVerificable() {
        EnlaceAnalizado e = AnalizadorEnlaces.analizar("https://www.mitiendita.com/catalogo");

        assertThat(e.clasificacion()).isEqualTo(Clasificacion.NO_VERIFICABLE);
        assertThat(e.dominio()).isEqualTo("mitiendita.com");
        assertThat(e.senal()).isNull();
    }
}
