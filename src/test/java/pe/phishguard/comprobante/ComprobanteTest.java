package pe.phishguard.comprobante;

import org.junit.jupiter.api.Test;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ComprobanteTest {

    private static final DatosComprobante VACIO = new DatosComprobante(null, null, null, null, null, null, null, null);

    @Test
    void imagenConMuchoTextoYSinDatosDePagoNoEsComprobante() {
        Comprobante c = nuevo();
        c.registrarLectura("SUNAT: Estimado contribuyente, tiene una deuda pendiente. Regularice en sunat-pagos.com", VACIO);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.NO_ES_COMPROBANTE);
    }

    @Test
    void comprobanteBorrosoConPocoTextoEsLecturaInsuficiente() {
        Comprobante c = nuevo();
        c.registrarLectura("Yape 1 5", VACIO);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LECTURA_INSUFICIENTE);
    }

    @Test
    void siSeVeElMontoSigueSiendoComprobanteAunqueFaltenDatos() {
        Comprobante c = nuevo();
        var datos = new DatosComprobante(Billetera.YAPE, new BigDecimal("20"), null, null, null, null, null, null);
        c.registrarLectura("¡Yapeaste! S/ 20 un texto largo con muchas palabras pero sin fecha ni operación", datos);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LECTURA_INSUFICIENTE);
    }

    private static Comprobante nuevo() {
        return new Comprobante("wamid.X", "51987654321", null, "Rosa", Instant.now(), null);
    }
}
