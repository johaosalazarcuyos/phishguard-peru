package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.comprobante.Senal;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.consulta.TipoConsulta;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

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

    @Test
    void muestraLasSenalesYCambiaElIconoSiHayUnaAlerta() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));
        c.registrarSenales(List.of(new Senal(Senal.Tipo.OPERACION_REPETIDA, "Este N.° de operación ya se registró antes (PG-000003).")));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto).startsWith("⚠️").contains("Señales a revisar").contains("PG-000003")
                .contains("confirma sí o sí el abono");
    }

    @Test
    void unaSenalDeGravedadMediaTambienCambiaElIcono() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("60"),
                LocalDate.of(2026, 10, 8), LocalTime.of(18, 40), "Pedro Cas*", "318", "39882858", "853"));
        c.registrarSenales(List.of(new Senal(Senal.Tipo.COMPROBANTE_ANTIGUO, "El comprobante es de hace 6 días.")));

        assertThat(Mensajes.comprobanteRegistrado(c)).startsWith("⚠️").contains("hace 6 días");
    }

    @Test
    void imagenSinNingunDatoNoSeTrataComoComprobante() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(null, null, null, null, null, null, null, null));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LECTURA_INSUFICIENTE);
        assertThat(texto).contains("No encontré datos de un comprobante").doesNotContain("Recibimos tu comprobante");
    }

    @Test
    void desactivaLosEnlacesParaQueNoSePuedanTocar() {
        assertThat(Mensajes.desactivarEnlace("https://sunat-pagos.com/deuda")).isEqualTo("sunat-pagos[.]com/deuda");
        assertThat(Mensajes.desactivarEnlace("bit.ly/abc")).isEqualTo("bit[.]ly/abc");
    }

    @Test
    void respuestaDeEnlaceIncluyeCodigoEnlacesYConsejo() throws Exception {
        var consulta = new Consulta("wamid.E", "51987654321", null, "Rosa", Instant.now(), TipoConsulta.ENLACE,
                "pague en sunat-pagos.com/deuda", List.of("sunat-pagos.com/deuda"), null);
        Field id = Consulta.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(consulta, 4L);

        String texto = Mensajes.consultaRegistrada(consulta);

        assertThat(texto).contains("PM-000004").contains("• sunat-pagos[.]com/deuda")
                .contains("no abras enlaces").doesNotContain("sunat-pagos.com");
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
