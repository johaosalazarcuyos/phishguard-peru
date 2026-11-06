package pe.phishguard.comprobante;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.client.RestClientException;
import pe.phishguard.comprobante.ComprobanteService.SolicitudRecepcion;
import pe.phishguard.config.StorageProperties;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;
import pe.phishguard.lectura.LecturaService;
import pe.phishguard.whatsapp.WhatsAppClient;
import pe.phishguard.whatsapp.WhatsAppClient.DownloadedMedia;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ComprobanteServiceTest {

    @TempDir
    Path tempDir;

    private ComprobanteRepository repository;
    private WhatsAppClient whatsAppClient;
    private LecturaService lecturaService;
    private DetectorInconsistencias detector;
    private ComprobanteService service;

    @BeforeEach
    void setUp() {
        repository = mock(ComprobanteRepository.class);
        whatsAppClient = mock(WhatsAppClient.class);
        lecturaService = mock(LecturaService.class);
        when(repository.save(any(Comprobante.class))).thenAnswer(inv -> inv.getArgument(0));
        when(lecturaService.leer(any(), any())).thenReturn(Optional.empty());
        var props = new StorageProperties(tempDir.toString(), 1024);
        detector = mock(DetectorInconsistencias.class);
        when(detector.detectar(any())).thenReturn(List.of());
        service = new ComprobanteService(repository, whatsAppClient, new ArchivoStorage(props), lecturaService, detector,
                new DetectorEdicionImagen(), props);
    }

    @Test
    void registraLosDatosLeidosPorOcr() {
        when(whatsAppClient.downloadMedia("MEDIA1")).thenReturn(new DownloadedMedia(new byte[]{1}, "image/jpeg", 1L));
        var datos = new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"), LocalDate.of(2026, 10, 12),
                LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853");
        when(lecturaService.leer(any(), any())).thenReturn(Optional.of(new LecturaService.Lectura("texto", datos)));

        Comprobante c = ((ResultadoRecepcion.Registrado) service.recibir(solicitud())).comprobante();

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LEIDO);
        assertThat(c.getMonto()).isEqualByComparingTo("1500");
        assertThat(c.getNumeroOperacion()).isEqualTo("26043158");
    }

    @Test
    void marcaLecturaInsuficienteSiFaltanDatosClave() {
        when(whatsAppClient.downloadMedia("MEDIA1")).thenReturn(new DownloadedMedia(new byte[]{1}, "image/jpeg", 1L));
        var datos = new DatosComprobante(null, null, null, null, null, null, null, null);
        when(lecturaService.leer(any(), any())).thenReturn(Optional.of(new LecturaService.Lectura("", datos)));

        Comprobante c = ((ResultadoRecepcion.Registrado) service.recibir(solicitud())).comprobante();

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LECTURA_INSUFICIENTE);
    }

    @Test
    void registraImagenValidaYLaGuardaEnDisco() throws Exception {
        byte[] imagen = {1, 2, 3, 4};
        when(whatsAppClient.downloadMedia("MEDIA1")).thenReturn(new DownloadedMedia(imagen, "image/jpeg", 4L));

        var resultado = service.recibir(solicitud());

        assertThat(resultado).isInstanceOf(ResultadoRecepcion.Registrado.class);
        Comprobante c = ((ResultadoRecepcion.Registrado) resultado).comprobante();
        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.RECIBIDO);
        assertThat(c.getTelefono()).isEqualTo("51987654321");
        assertThat(c.getSha256()).hasSize(64);
        assertThat(c.getRutaArchivo()).endsWith(".jpg");
        assertThat(Files.readAllBytes(tempDir.resolve(c.getRutaArchivo()))).isEqualTo(imagen);
    }

    @Test
    void ignoraMensajeYaProcesado() {
        when(repository.existsByWaMessageId("wamid.ABC")).thenReturn(true);

        var resultado = service.recibir(solicitud());

        assertThat(resultado).isInstanceOf(ResultadoRecepcion.Duplicado.class);
        verify(whatsAppClient, never()).downloadMedia(any());
    }

    @Test
    void marcaErrorCuandoFallaLaDescarga() {
        when(whatsAppClient.downloadMedia("MEDIA1")).thenThrow(new RestClientException("timeout"));

        var resultado = service.recibir(solicitud());

        assertThat(resultado).isInstanceOf(ResultadoRecepcion.Fallido.class);
        assertThat(((ResultadoRecepcion.Fallido) resultado).comprobante().getEstado())
                .isEqualTo(EstadoComprobante.ERROR_RECEPCION);
    }

    @Test
    void rechazaArchivoQueSuperaElLimite() {
        when(whatsAppClient.downloadMedia("MEDIA1"))
                .thenReturn(new DownloadedMedia(new byte[2048], "image/jpeg", 2048L));

        var resultado = service.recibir(solicitud());

        assertThat(resultado).isInstanceOf(ResultadoRecepcion.ArchivoInvalido.class);
    }

    @Test
    void rechazaTipoQueNoEsImagen() {
        when(whatsAppClient.downloadMedia("MEDIA1"))
                .thenReturn(new DownloadedMedia(new byte[]{1}, "application/pdf", 1L));

        var resultado = service.recibir(solicitud());

        assertThat(resultado).isInstanceOf(ResultadoRecepcion.ArchivoInvalido.class);
    }

    @Test
    void enlazaElReenvioConLaCapturaIlegibleAnteriorDelMismoUsuario() throws Exception {
        when(whatsAppClient.downloadMedia("MEDIA1")).thenReturn(new DownloadedMedia(new byte[]{1}, "image/jpeg", 1L));
        var datos = new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"), LocalDate.of(2026, 10, 12),
                LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853");
        when(lecturaService.leer(any(), any())).thenReturn(Optional.of(new LecturaService.Lectura("texto", datos)));
        Comprobante anterior = new Comprobante("wamid.OLD", "51987654321", null, "Rosa", Instant.ofEpochSecond(1760424900), null);
        var id = Comprobante.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(anterior, 12L);
        when(repository.findFirstByTelefonoAndEstadoInAndRecibidoEnAfterAndIdNotOrderByIdDesc(
                eq("51987654321"), any(), eq(Instant.ofEpochSecond(1760423400)), any()))
                .thenReturn(Optional.of(anterior));

        Comprobante c = ((ResultadoRecepcion.Registrado) service.recibir(solicitud())).comprobante();

        assertThat(c.getReenvioDe()).isEqualTo(12L);
    }

    @Test
    void sinCapturaAnteriorNoHayReenvio() {
        when(whatsAppClient.downloadMedia("MEDIA1")).thenReturn(new DownloadedMedia(new byte[]{1}, "image/jpeg", 1L));

        Comprobante c = ((ResultadoRecepcion.Registrado) service.recibir(solicitud())).comprobante();

        assertThat(c.getReenvioDe()).isNull();
    }

    private static SolicitudRecepcion solicitud() {
        return new SolicitudRecepcion("wamid.ABC", "51987654321", null, "Rosa",
                Instant.ofEpochSecond(1760425200), "MEDIA1", "image/jpeg", null);
    }
}
