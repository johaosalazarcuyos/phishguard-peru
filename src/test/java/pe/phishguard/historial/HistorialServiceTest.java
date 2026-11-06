package pe.phishguard.historial;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import pe.phishguard.analisis.NivelRiesgo;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.comprobante.Senal;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.consulta.ConsultaRepository;
import pe.phishguard.consulta.TipoConsulta;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** E06 · HU-19 y HU-20: historial unificado, búsqueda y filtros sobre la base real. */
@DataJpaTest
@Import({HistorialService.class, TiempoConfig.class})
class HistorialServiceTest {

    @Autowired
    private HistorialService historial;

    @Autowired
    private ComprobanteRepository comprobantes;

    @Autowired
    private ConsultaRepository consultas;

    private final Instant ahora = Instant.now();

    @BeforeEach
    void datos() {
        comprobantes.save(leido("wamid.1", "26043158", ahora.minus(1, ChronoUnit.HOURS), List.of()));
        comprobantes.save(leido("wamid.2", "26043158", ahora.minus(30, ChronoUnit.MINUTES),
                List.of(new Senal(Senal.Tipo.OPERACION_REPETIDA, "Repetido"))));
        // Una captura que no era comprobante: aparece una sola vez, como consulta CAPTURA
        var captura = new Comprobante("wamid.3", "51911111111", null, "Luis", ahora.minus(20, ChronoUnit.MINUTES), null);
        captura.registrarLectura("SUNAT: regularice hoy en https://sunat-pagos.com",
                new DatosComprobante(null, null, null, null, null, null, null, null));
        comprobantes.save(captura);
        consultas.save(consulta("wamid.4", TipoConsulta.CAPTURA, "SUNAT: regularice hoy en sunat-pagos.com",
                List.of("sunat-pagos.com"), NivelRiesgo.ALTO, ahora.minus(20, ChronoUnit.MINUTES)));
        consultas.save(consulta("wamid.5", TipoConsulta.MENSAJE, "Hola, ¿me confirmas el pedido?", List.of(),
                NivelRiesgo.NO_CONCLUYENTE, ahora.minus(10, ChronoUnit.MINUTES)));
        consultas.save(consulta("wamid.6", TipoConsulta.ENLACE, "Mira https://viabcp.com",
                List.of("https://viabcp.com"), NivelRiesgo.BAJO, ahora.minus(40, ChronoUnit.DAYS)));
    }

    @Test
    void uneComprobantesYConsultasDelMasRecienteAlMasAntiguo() {
        var pagina = historial.buscar(filtro(null, null, null, null));

        assertThat(pagina.total()).isEqualTo(4);
        assertThat(pagina.elementos()).extracting(Revision::tipo).containsExactly(
                Revision.Tipo.MENSAJE, Revision.Tipo.CAPTURA, Revision.Tipo.COMPROBANTE, Revision.Tipo.COMPROBANTE);
        assertThat(pagina.elementos().get(2).nivel()).isEqualTo(NivelRiesgo.ALTO);
        assertThat(pagina.elementos().get(2).resumen()).isEqualTo("Yape · S/ 50.00 · op. 26043158");
        assertThat(pagina.elementos().get(2).telefonoEnmascarado()).isEqualTo("•••321");
    }

    @Test
    void filtraPorTipoNivelYTextoSinImportarTildesNiMayusculas() {
        assertThat(historial.buscar(filtro(null, Revision.Tipo.COMPROBANTE, null, null)).total()).isEqualTo(2);
        assertThat(historial.buscar(filtro(null, null, NivelRiesgo.ALTO, null)).elementos())
                .extracting(Revision::tipo).containsExactlyInAnyOrder(Revision.Tipo.CAPTURA, Revision.Tipo.COMPROBANTE);
        assertThat(historial.buscar(filtro("SUNAT-PAGOS", null, null, null)).elementos())
                .singleElement().extracting(Revision::tipo).isEqualTo(Revision.Tipo.CAPTURA);
        assertThat(historial.buscar(filtro("26043158", null, null, null)).total()).isEqualTo(2);
        assertThat(historial.buscar(filtro("confirmas el pedido", null, null, null)).total()).isEqualTo(1);
        var porCodigo = historial.buscar(filtro(null, Revision.Tipo.MENSAJE, null, null)).elementos().getFirst();
        assertThat(historial.buscar(filtro(porCodigo.codigo().toLowerCase(), null, null, null)).elementos())
                .extracting(Revision::codigo).contains(porCodigo.codigo());
    }

    @Test
    void usaLosUltimos30DiasPorDefectoYAceptaOtroRango() {
        LocalDate hoy = LocalDate.now(TiempoConfig.ZONA_PERU);

        var porDefecto = historial.buscar(filtro(null, null, null, null));
        assertThat(porDefecto.desde()).isEqualTo(hoy.minusDays(30));
        assertThat(porDefecto.elementos()).noneMatch(r -> r.tipo() == Revision.Tipo.ENLACE);

        var conAntiguo = historial.buscar(new HistorialService.Filtro(null, null, null, hoy.minusDays(60), hoy, 0));
        assertThat(conAntiguo.total()).isEqualTo(5);
        // Fechas al revés se corrigen solas
        var invertido = historial.buscar(new HistorialService.Filtro(null, null, null, hoy, hoy.minusDays(60), 0));
        assertThat(invertido.total()).isEqualTo(5);
    }

    private static HistorialService.Filtro filtro(String texto, Revision.Tipo tipo, NivelRiesgo nivel, Integer pagina) {
        return new HistorialService.Filtro(texto, tipo, nivel, null, null, pagina == null ? 0 : pagina);
    }

    private static Comprobante leido(String waId, String operacion, Instant recibido, List<Senal> senales) {
        var c = new Comprobante(waId, "51987654321", null, "Rosa", recibido, null);
        c.registrarArchivo("image/jpeg", 10, waId, waId + ".jpg");
        c.registrarLectura("texto", new DatosComprobante(Billetera.YAPE, new BigDecimal("50"), LocalDate.now(),
                null, null, "158", operacion, null));
        c.registrarSenales(senales);
        return c;
    }

    private static Consulta consulta(String waId, TipoConsulta tipo, String texto, List<String> enlaces,
                                     NivelRiesgo nivel, Instant recibido) {
        var c = new Consulta(waId, "51922222222", null, "Ana", recibido, tipo, texto, enlaces, null);
        c.registrarNivelRiesgo(nivel);
        return c;
    }
}
