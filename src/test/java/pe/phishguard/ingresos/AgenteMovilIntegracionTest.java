package pe.phishguard.ingresos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;
import pe.phishguard.whatsapp.WhatsAppClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Agente móvil de punta a punta con la aplicación completa (H2 en modo PostgreSQL y migraciones de Flyway):
 * vincular el celular, recibir notificaciones, verificar comprobantes y armar el reporte.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:agente-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "phishguard.storage-dir=target/test-storage"
})
@AutoConfigureMockMvc
class AgenteMovilIntegracionTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DispositivoService dispositivos;

    @Autowired
    private ConciliacionService conciliacion;

    @Autowired
    private ComprobanteRepository comprobantes;

    @Autowired
    private ReporteService reportes;

    @MockitoBean
    private WhatsAppClient whatsAppClient;

    private String vincular() throws Exception {
        String codigo = dispositivos.crear("Celular de caja " + UUID.randomUUID().toString().substring(0, 4)).codigo();
        String respuesta = mvc.perform(post("/api/agente/vincular").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"%s\",\"modelo\":\"Pixel 8\"}".formatted(codigo.toLowerCase())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return respuesta.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private String enviar(String token, String clave, String titulo, String texto) throws Exception {
        return enviar(token, clave, titulo, texto, Instant.now().toEpochMilli());
    }

    private String enviar(String token, String clave, String titulo, String texto, long publicadoEn) throws Exception {
        String json = """
                {"notificaciones":[{"clave":"%s","paquete":"com.bcp.innovacxion.yapeapp","titulo":"%s",
                "texto":"%s","publicadoEn":%d}]}""".formatted(clave, titulo, texto, publicadoEn);
        return mvc.perform(post("/api/agente/notificaciones").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private Comprobante comprobante(String monto) {
        var c = new Comprobante("wamid.ag-" + UUID.randomUUID(), "51900000777", null, "Rosa", Instant.now(), null);
        c.registrarArchivo("image/jpeg", 2048, UUID.randomUUID().toString(), "x.jpg");
        c.registrarLectura("YAPE", new DatosComprobante(Billetera.YAPE, new BigDecimal(monto),
                LocalDate.now(TiempoConfig.ZONA_PERU), LocalTime.now(TiempoConfig.ZONA_PERU).truncatedTo(ChronoUnit.MINUTES),
                "Bodega Rosa", "158", String.valueOf(System.nanoTime() % 100000000), "321"));
        return comprobantes.save(c);
    }

    @Test
    void unCodigoInvalidoOYaUsadoNoVincula() throws Exception {
        mvc.perform(post("/api/agente/vincular").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"ZZZZ-ZZZZ\"}"))
                .andExpect(status().isUnauthorized());

        String codigo = dispositivos.crear("Celular A").codigo();
        mvc.perform(post("/api/agente/vincular").contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"%s\"}".formatted(codigo))).andExpect(status().isOk());
        mvc.perform(post("/api/agente/vincular").contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"%s\"}".formatted(codigo))).andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenOConTokenFalsoNoSeAceptanNotificaciones() throws Exception {
        mvc.perform(post("/api/agente/notificaciones").contentType(MediaType.APPLICATION_JSON)
                .content("{\"notificaciones\":[]}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/agente/notificaciones").header("Authorization", "Bearer falso")
                .contentType(MediaType.APPLICATION_JSON).content("{\"notificaciones\":[]}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/agente/estado")).andExpect(status().isUnauthorized());
    }

    @Test
    void registraIngresosIgnoraPagosPropiosYNoDuplica() throws Exception {
        String token = vincular();
        mvc.perform(get("/api/agente/estado").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(true));

        long publicado = Instant.now().toEpochMilli();
        assertThat(enviar(token, "n1", "Yape", "Juan Perez te envió un pago por S/ 41.30", publicado))
                .contains("\"ingresos\":1");
        assertThat(enviar(token, "n2", "Yape", "Yapeaste S/ 41.30 a Juan Perez")).contains("\"ingresos\":0");
        // El celular reenvía la misma notificación (misma clave y hora): no se registra dos veces
        assertThat(enviar(token, "n1", "Yape", "Juan Perez te envió un pago por S/ 41.30", publicado))
                .contains("\"ingresos\":0");
    }

    @Test
    void verificaElComprobanteSoloUnaVezConElMismoPago() throws Exception {
        String token = vincular();
        enviar(token, "v1", "Yape", "María López te envió un pago por S/ 57.90");

        var primero = comprobante("57.90");
        var segundo = comprobante("57.90"); // la misma captura enviada otra vez

        var v1 = conciliacion.verificar(primero);
        assertThat(v1).isInstanceOf(ConciliacionService.Verificacion.Verificado.class);
        assertThat(((ConciliacionService.Verificacion.Verificado) v1).ingreso().getPagador()).isEqualTo("Maria Lopez");
        assertThat(conciliacion.verificar(segundo)).isInstanceOf(ConciliacionService.Verificacion.Pendiente.class);
        // Volver a verificar el primero da el mismo resultado
        assertThat(conciliacion.verificar(primero)).isInstanceOf(ConciliacionService.Verificacion.Verificado.class);
    }

    @Test
    void siElPagoLlegaDespuesAvisaAlTrabajador() throws Exception {
        String token = vincular();
        var c = comprobante("63.10");
        assertThat(conciliacion.verificar(c)).isInstanceOf(ConciliacionService.Verificacion.Pendiente.class);

        assertThat(enviar(token, "t1", "Yape", "Carlos Ruiz te envió un pago por S/ 63.10"))
                .contains("\"verificadas\":1");

        verify(whatsAppClient, timeout(5000)).sendButtons(any(), contains("Ya llegó el pago"), any());
        assertThat(conciliacion.verificar(c)).isInstanceOf(ConciliacionService.Verificacion.Verificado.class);
    }

    @Test
    void unCelularDesvinculadoYaNoPuedeEnviar() throws Exception {
        String token = vincular();
        var d = dispositivos.autenticar(token).orElseThrow();
        dispositivos.revocar(d.getId());

        mvc.perform(post("/api/agente/notificaciones").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"notificaciones\":[]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void elReporteSumaLosIngresosYSenalaLosComprobantesSinPago() throws Exception {
        String token = vincular();
        enviar(token, "r1", "Yape", "Ana Torres te envió un pago por S/ 12.40");
        var sinPago = comprobante("999.90");
        conciliacion.verificar(sinPago);

        var r = reportes.generar(LocalDate.now(TiempoConfig.ZONA_PERU));

        assertThat(r.cantidad()).isGreaterThanOrEqualTo(1);
        assertThat(r.monto()).isGreaterThanOrEqualTo(new BigDecimal("12.40"));
        assertThat(r.sinVerificar()).extracting(Comprobante::getId).contains(sinPago.getId());
    }
}
