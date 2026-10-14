package pe.phishguard.comprobante;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.client.RestClientException;
import pe.phishguard.comprobante.ComprobanteService.SolicitudRecepcion;
import pe.phishguard.config.StorageProperties;
import pe.phishguard.whatsapp.WhatsAppClient;
import pe.phishguard.whatsapp.WhatsAppClient.DownloadedMedia;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ComprobanteServiceTest {

    @TempDir
    Path tempDir;

    private ComprobanteRepository repository;
    private WhatsAppClient whatsAppClient;
    private ComprobanteService service;

    @BeforeEach
    void setUp() {
        repository = mock(ComprobanteRepository.class);
        whatsAppClient = mock(WhatsAppClient.class);
        when(repository.save(any(Comprobante.class))).thenAnswer(inv -> inv.getArgument(0));
        var props = new StorageProperties(tempDir.toString(), 1024);
        service = new ComprobanteService(repository, whatsAppClient, new ArchivoStorage(props), props);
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

    private static SolicitudRecepcion solicitud() {
        return new SolicitudRecepcion("wamid.ABC", "51987654321", null, "Rosa",
                Instant.ofEpochSecond(1760425200), "MEDIA1", "image/jpeg", null);
    }
}
