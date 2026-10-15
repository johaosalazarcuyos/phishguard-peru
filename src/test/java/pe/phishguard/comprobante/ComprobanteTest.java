package pe.phishguard.comprobante;

import org.junit.jupiter.api.Test;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.ComprobanteParser;
import pe.phishguard.lectura.DatosComprobante;
import pe.phishguard.lectura.ExtractorEnlaces;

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
    void smsFraudulentoConMontoYEnlaceEsCapturaNoComprobante() {
        Comprobante c = nuevo();
        var datos = new DatosComprobante(null, new BigDecimal("1280.00"), null, null, null, null, null, null);
        c.registrarLectura("SUNAT: su RUC tiene una deuda de S/ 1,280.00. Regularice en sunat-pagos-online.com/deuda", datos);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.NO_ES_COMPROBANTE);
    }

    @Test
    void salidaRealDeOcrDeUnSmsFicticioSeClasificaComoCaptura() {
        // Texto devuelto por OCR.space para docs/pruebas/sms-ficticio.jpg (dominio inventado).
        String texto = """
                SUNAT-AVISO
                SUNAT: Estimado contribuyente,
                su RUC tiene una deuda pendiente
                de S/ 1,280.00. Regularice hoy
                para evitar la clausura de su
                negocio ingresando a:
                sunat-pagos-online.com/deuda
                Atte. Mesa de Partes Virtual
                Hoy 10:42 a. m.
                """;
        Comprobante c = nuevo();
        c.registrarLectura(texto, new ComprobanteParser().parse(texto));

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.NO_ES_COMPROBANTE);
        assertThat(ExtractorEnlaces.extraer(texto)).containsExactly("sunat-pagos-online.com/deuda");
    }

    @Test
    void basuraDelOcrDeUnaImagenBorrosaNoCuentaComoTexto() {
        // Salida real de OCR.space para docs/pruebas/casos/08-yape-borroso.jpg.
        String texto = "pepe\nAmd\n�\n45\n٢١٧٩\nاوالها\nالر٦  ٢ ال١ او";
        Comprobante c = nuevo();
        c.registrarLectura(texto, new ComprobanteParser().parse(texto));

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LECTURA_INSUFICIENTE);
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
