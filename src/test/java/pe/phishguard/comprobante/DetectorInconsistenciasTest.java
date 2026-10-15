package pe.phishguard.comprobante;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DetectorInconsistenciasTest {

    /** "Ahora" fijo: 14/10/2026 15:00 hora de Lima. */
    private static final Clock RELOJ = Clock.fixed(
            ZonedDateTime.of(2026, 10, 14, 15, 0, 0, 0, TiempoConfig.ZONA_PERU).toInstant(), TiempoConfig.ZONA_PERU);

    private ComprobanteRepository repository;
    private DetectorInconsistencias detector;

    @BeforeEach
    void setUp() {
        repository = mock(ComprobanteRepository.class);
        when(repository.findFirstByBilleteraAndNumeroOperacionAndIdNotOrderByIdAsc(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.findFirstBySha256AndIdNotOrderByIdAsc(any(), any())).thenReturn(Optional.empty());
        detector = new DetectorInconsistencias(repository, RELOJ);
    }

    @Test
    void comprobanteNormalDeHoyNoTieneSenales() throws Exception {
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(14, 50), "158", "26043158"));

        assertThat(detector.detectar(c)).isEmpty();
    }

    @Test
    void detectaNumeroDeOperacionRepetido() throws Exception {
        var anterior = comprobante(3, datos(LocalDate.of(2026, 10, 14), LocalTime.of(9, 0), "111", "26043158"));
        when(repository.findFirstByBilleteraAndNumeroOperacionAndIdNotOrderByIdAsc(Billetera.YAPE, "26043158", 10L))
                .thenReturn(Optional.of(anterior));
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(14, 50), "158", "26043158"));

        var senales = detector.detectar(c);

        assertThat(senales).extracting(Senal::tipo).containsExactly(Senal.Tipo.OPERACION_REPETIDA);
        assertThat(senales.getFirst().detalle()).contains("PG-000003");
        assertThat(senales.getFirst().esAlta()).isTrue();
    }

    @Test
    void detectaImagenRepetida() throws Exception {
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(14, 50), "158", "26043158"));
        when(repository.findFirstBySha256AndIdNotOrderByIdAsc("hash", 10L))
                .thenReturn(Optional.of(comprobante(5, datos(null, null, null, null))));

        assertThat(detector.detectar(c)).extracting(Senal::tipo).containsExactly(Senal.Tipo.IMAGEN_REPETIDA);
    }

    @Test
    void detectaFechaFutura() throws Exception {
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(18, 0), "158", "1"));

        assertThat(detector.detectar(c)).extracting(Senal::tipo).containsExactly(Senal.Tipo.FECHA_FUTURA);
    }

    @Test
    void toleraRelojesLigeramenteAdelantados() throws Exception {
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(15, 5), "158", "1"));

        assertThat(detector.detectar(c)).isEmpty();
    }

    @Test
    void detectaComprobanteAntiguoPeroToleraElDeAyer() throws Exception {
        var ayer = comprobante(10, datos(LocalDate.of(2026, 10, 13), LocalTime.of(23, 50), "158", "1"));
        var antiguo = comprobante(11, datos(LocalDate.of(2026, 10, 9), LocalTime.of(10, 0), "158", "2"));

        assertThat(detector.detectar(ayer)).isEmpty();
        assertThat(detector.detectar(antiguo)).extracting(Senal::tipo).containsExactly(Senal.Tipo.COMPROBANTE_ANTIGUO);
        assertThat(detector.detectar(antiguo).getFirst().detalle()).contains("5 días");
    }

    @Test
    void detectaYapeSinCodigoDeSeguridad() throws Exception {
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(14, 0), null, "26043158"));

        assertThat(detector.detectar(c)).extracting(Senal::tipo).containsExactly(Senal.Tipo.SIN_CODIGO_SEGURIDAD);
    }

    @Test
    void noMarcaSinCodigoSiLaEtiquetaSeVePeroLosDigitosNo() throws Exception {
        // Caso real de docs/pruebas/casos/11-yape-borroso-leve.jpg: el desenfoque borró solo los dígitos.
        var c = comprobante(10, datos(LocalDate.of(2026, 10, 14), LocalTime.of(14, 0), null, "26043158"),
                "¡Yapeaste!\nS/ 27\nCÓDIGO DE SEGURIDAD\nNro. de operación 26043158");

        assertThat(detector.detectar(c)).isEmpty();
    }

    @Test
    void detectaMontoInvalido() throws Exception {
        var datos = new DatosComprobante(Billetera.YAPE, BigDecimal.ZERO, LocalDate.of(2026, 10, 14),
                LocalTime.of(14, 0), null, "158", "1", null);

        assertThat(detector.detectar(comprobante(10, datos))).extracting(Senal::tipo)
                .containsExactly(Senal.Tipo.MONTO_INVALIDO);
    }

    private static DatosComprobante datos(LocalDate fecha, LocalTime hora, String codigo, String operacion) {
        return new DatosComprobante(Billetera.YAPE, new BigDecimal("50"), fecha, hora, "Rosa Pér*", codigo, operacion, "853");
    }

    private static Comprobante comprobante(long id, DatosComprobante datos) throws Exception {
        return comprobante(id, datos, "texto");
    }

    private static Comprobante comprobante(long id, DatosComprobante datos, String textoOcr) throws Exception {
        var c = new Comprobante("wamid." + id, "51987654321", null, "Rosa", Instant.parse("2026-10-14T14:00:00Z"), null);
        Field f = Comprobante.class.getDeclaredField("id");
        f.setAccessible(true);
        f.set(c, id);
        c.registrarArchivo("image/jpeg", 10, "hash", "x.jpg");
        c.registrarLectura(textoOcr, datos);
        return c;
    }
}
