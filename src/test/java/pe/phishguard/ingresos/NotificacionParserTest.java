package pe.phishguard.ingresos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import pe.phishguard.lectura.Billetera;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class NotificacionParserTest {

    private static final String YAPE = "com.bcp.innovacxion.yapeapp";
    private static final String BANCO = "pe.com.interbank.mobilebanking";

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Yape | Juan Pérez te envió un pago por S/ 35.00 | 35.00 | Juan Perez",
            "¡Yape! | Rosa Quispe te yapeó S/ 12.5 | 12.50 | Rosa Quispe",
            "Yape | Te yapearon S/ 8 | 8.00 |",
            "Yape | Luis M. Rojas te envió un pago por S/ 1,250.90. El cód. de seguridad es: 123 | 1250.90 | Luis M. Rojas"})
    void reconoceIngresosDeYape(String titulo, String texto, String monto, String pagador) {
        var r = NotificacionParser.reconocer(YAPE, titulo, texto).orElseThrow();

        assertThat(r.billetera()).isEqualTo(Billetera.YAPE);
        assertThat(r.monto()).isEqualByComparingTo(new BigDecimal(monto));
        assertThat(r.pagador()).isEqualTo(pagador);
    }

    @Test
    void reconoceUnPlinQueLlegaPorLaAppDelBanco() {
        var r = NotificacionParser.reconocer(BANCO, "Interbank", "Recibiste un Plin de S/ 80.00 de María López.")
                .orElseThrow();

        assertThat(r.billetera()).isEqualTo(Billetera.PLIN);
        assertThat(r.monto()).isEqualByComparingTo("80.00");
        assertThat(r.pagador()).isEqualTo("Maria Lopez");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Yapeaste S/ 20.00 a Juan Pérez",
            "Enviaste un Plin de S/ 15.00 a Ana",
            "Tu pago de S/ 50 con Yape fue exitoso",
            "Yape: tu código de verificación es 123456",
            "Recuerda actualizar tu app de Yape"})
    void ignoraLoQueNoEsUnIngreso(String texto) {
        assertThat(NotificacionParser.reconocer(YAPE, "Yape", texto)).isEmpty();
    }

    @Test
    void ignoraNotificacionesDeOtrasAppsSinYapeNiPlin() {
        assertThat(NotificacionParser.reconocer("com.whatsapp", "Mamá", "Te envié S/ 20 para el pan")).isEmpty();
        assertThat(NotificacionParser.reconocer(BANCO, "Interbank", "Recibiste una transferencia de S/ 100")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"35, 35.00", "35.5, 35.50", "'35,50', 35.50", "'1,250.90', 1250.90", "'1.250,90', 1250.90"})
    void interpretaMontosConDistintosSeparadores(String texto, String esperado) {
        assertThat(NotificacionParser.monto(texto)).hasValueSatisfying(
                m -> assertThat(m).isEqualByComparingTo(esperado));
    }

    @Test
    void rechazaMontosAbsurdos() {
        assertThat(NotificacionParser.monto("0")).isEmpty();
        assertThat(NotificacionParser.monto("999999")).isEmpty();
    }
}
