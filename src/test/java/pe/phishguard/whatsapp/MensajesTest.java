package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class MensajesTest {

    @Test
    void muestraLosDatosLeidosYElAviso() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LEIDO);
        assertThat(texto)
                .contains("PG-000001")
                .contains("• Billetera: Yape")
                .contains("• Monto: S/ 1,500.00")
                .contains("• Fecha: 12/10/2026, 6:56")
                .contains("• N.° de operación: 26043158")
                .contains("• Código de seguridad: 158")
                .contains("no confirman que el pago exista");
    }

    @Test
    void pideOtraCapturaSiLaLecturaEsInsuficiente() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("20"),
                null, null, null, null, null, null));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto).contains("no pudimos leer todos sus datos").contains("• Monto: S/ 20.00")
                .contains("captura más nítida");
    }

    private static Comprobante comprobante(DatosComprobante datos) throws Exception {
        Comprobante c = new Comprobante("wamid.X", "51987654321", null, "Rosa", Instant.now(), null);
        Field id = Comprobante.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(c, 1L);
        c.registrarLectura("texto", datos);
        return c;
    }
}
