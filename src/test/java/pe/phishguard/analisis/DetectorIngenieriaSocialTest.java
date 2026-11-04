package pe.phishguard.analisis;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.phishguard.analisis.SenalRiesgo.Tipo;

import static org.assertj.core.api.Assertions.assertThat;

class DetectorIngenieriaSocialTest {

    @Test
    void detectaLosTrucosDeUnSmsDeLaSunatFalso() {
        var senales = DetectorIngenieriaSocial.detectar(
                "SUNAT: Su RUC será BLOQUEADO por una deuda pendiente. Regularice HOY MISMO ingresando al siguiente enlace.");

        assertThat(senales).extracting(SenalRiesgo::tipo)
                .containsExactly(Tipo.URGENCIA, Tipo.AMENAZA, Tipo.INVITA_A_ENTRAR);
    }

    @Test
    void pedirClavesOCodigosEsUnaSenalAlta() {
        var senales = DetectorIngenieriaSocial.detectar("Para recibir tu premio envíanos el código que te llegó por SMS");

        assertThat(senales).extracting(SenalRiesgo::tipo).contains(Tipo.PIDE_DATOS, Tipo.PREMIO);
        assertThat(senales.getFirst().esAlta()).isTrue();
        assertThat(senales.getFirst().detalle()).contains("«codigo que te llego»");
    }

    @Test
    void cadaTipoSeReportaUnaSolaVez() {
        var senales = DetectorIngenieriaSocial.detectar("urgente urgente, último aviso, responde en 2 horas");

        assertThat(senales).extracting(SenalRiesgo::tipo).containsExactly(Tipo.URGENCIA);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Hola, ¿a qué hora abren mañana?",
            "Te mando el pedido de 3 polos talla M para el sábado",
            "Gracias por tu compra, vuelve pronto"
    })
    void unMensajeNormalNoTieneSenales(String texto) {
        assertThat(DetectorIngenieriaSocial.detectar(texto)).isEmpty();
    }
}
