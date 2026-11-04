package pe.phishguard.whatsapp;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteService;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.comprobante.ComprobanteService.SolicitudRecepcion;
import pe.phishguard.comprobante.ResultadoRecepcion;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.consulta.ConsultaService;
import pe.phishguard.consulta.TipoConsulta;
import pe.phishguard.contacto.ContactoService;

import java.util.List;
import java.util.Optional;
import pe.phishguard.whatsapp.dto.WebhookPayload.Media;
import pe.phishguard.whatsapp.dto.WebhookPayload.Message;
import pe.phishguard.whatsapp.dto.WebhookPayload.Text;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageProcessorTest {

    private static final Destinatario TELEFONO = new Destinatario("51987654321", null);

    private ComprobanteService comprobanteService;
    private WhatsAppClient whatsAppClient;
    private ContactoService contactoService;
    private ConsultaService consultaService;
    private ConsultaEstado consultaEstado;
    private MessageProcessor processor;

    @BeforeEach
    void setUp() {
        comprobanteService = mock(ComprobanteService.class);
        whatsAppClient = mock(WhatsAppClient.class);
        contactoService = mock(ContactoService.class);
        consultaService = mock(ConsultaService.class);
        consultaEstado = mock(ConsultaEstado.class);
        processor = new MessageProcessor(comprobanteService, whatsAppClient, contactoService, consultaService,
                consultaEstado);
    }

    @Test
    void respondeElEstadoCuandoPreguntanPorUnCodigo() {
        when(consultaEstado.responder(new ClasificadorTexto.CodigoConsultado("PG", 66), TELEFONO))
                .thenReturn("estado de PG-000066");

        processor.process(texto("estado PG-000066"), null);

        verify(whatsAppClient).sendText(TELEFONO, "estado de PG-000066");
        verify(consultaService, never()).registrarTexto(any(), any(), any(), any(), any(), any());
    }

    @Test
    void marcaElMensajeComoLeidoYSigueAunqueEsoFalle() {
        org.mockito.Mockito.doThrow(new RuntimeException("sin red")).when(whatsAppClient).marcarLeidoYEscribiendo(any());

        processor.process(texto("hola"), null);

        verify(whatsAppClient).marcarLeidoYEscribiendo("wamid.T");
        verify(whatsAppClient).sendText(TELEFONO, Mensajes.BIENVENIDA);
    }

    @Test
    void respondeLaGuiaDeValidacionSinRegistrarConsulta() {
        when(contactoService.registrar(any())).thenReturn(false);

        processor.process(texto("¿Cómo verifico un yape?"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.GUIA_VALIDACION);
        verify(consultaService, never()).registrarTexto(any(), any(), any(), any(), any(), any());
    }

    @Test
    void registraUnEnlaceComoConsulta() {
        Consulta consulta = consultaMock(TipoConsulta.ENLACE, "PM-000004", List.of("sunat-pagos.com/deuda"));
        when(consultaService.registrarTexto(any(), any(), any(), any(), any(), any())).thenReturn(Optional.of(consulta));

        processor.process(texto("pague su deuda en sunat-pagos.com/deuda"), null);

        verify(consultaService).registrarTexto(eq("wamid.T"), eq("51987654321"), any(), any(), any(),
                eq("pague su deuda en sunat-pagos.com/deuda"));
        verify(whatsAppClient).sendText(eq(TELEFONO), contains("PM-000004"));
    }

    @Test
    void registraUnMensajeLargoSinEnlace() {
        Consulta consulta = consultaMock(TipoConsulta.MENSAJE, "PM-000005", List.of());
        when(consultaService.registrarTexto(any(), any(), any(), any(), any(), any())).thenReturn(Optional.of(consulta));

        processor.process(texto("Soy de SUNAT, deposite hoy para evitar la clausura"), null);

        verify(whatsAppClient).sendText(eq(TELEFONO), contains("PM-000005"));
    }

    @Test
    void registraComoCapturaUnaImagenQueNoEsComprobante() {
        Comprobante imagen = mock(Comprobante.class);
        when(imagen.getEstado()).thenReturn(EstadoComprobante.NO_ES_COMPROBANTE);
        when(comprobanteService.recibir(any())).thenReturn(new ResultadoRecepcion.Registrado(imagen));
        Consulta consulta = consultaMock(TipoConsulta.CAPTURA, "PM-000006", List.of("bit.ly/abc"));
        when(consultaService.registrarCaptura(imagen)).thenReturn(Optional.of(consulta));

        processor.process(imagen("image", "image/jpeg"), null);

        verify(whatsAppClient).sendText(eq(TELEFONO), contains("PM-000006"));
        verify(whatsAppClient, never()).sendText(eq(TELEFONO), contains("Recibimos tu comprobante"));
    }

    @Test
    void enElPrimerContactoDaLaBienvenidaYTambienRegistraElEnlace() {
        when(contactoService.registrar("51987654321")).thenReturn(true);
        Consulta consulta = consultaMock(TipoConsulta.ENLACE, "PM-000007", List.of("bit.ly/x1"));
        when(consultaService.registrarTexto(any(), any(), any(), any(), any(), any())).thenReturn(Optional.of(consulta));

        processor.process(texto("me llegó esto bit.ly/x1"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.BIENVENIDA);
        verify(whatsAppClient).sendText(eq(TELEFONO), contains("PM-000007"));
    }

    private static Consulta consultaMock(TipoConsulta tipo, String codigo, List<String> enlaces) {
        Consulta c = mock(Consulta.class);
        when(c.getTipo()).thenReturn(tipo);
        when(c.codigo()).thenReturn(codigo);
        when(c.listaEnlaces()).thenReturn(enlaces);
        return c;
    }

    @Test
    void daLaBienvenidaEnElPrimerContactoAunqueNoSalude() {
        when(contactoService.registrar("51987654321")).thenReturn(true);

        processor.process(texto("necesito revisar algo"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.BIENVENIDA);
    }

    @Test
    void noRepiteLaBienvenidaAnteUnTextoCualquiera() {
        processor.process(texto("necesito revisar algo"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.NO_ENTENDIDO);
        verify(whatsAppClient, never()).sendText(TELEFONO, Mensajes.BIENVENIDA);
    }

    @Test
    void muestraLaBienvenidaCuandoPideAyuda() {
        processor.process(texto("Ayuda por favor"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.BIENVENIDA);
    }

    @Test
    void respondeBreveAnteUnaCortesia() {
        processor.process(texto("Gracias!"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.CORTESIA);
    }

    @Test
    void enviaBienvenidaYResultadoSiElPrimerMensajeEsUnaImagen() {
        when(contactoService.registrar("51987654321")).thenReturn(true);
        Comprobante comprobante = mock(Comprobante.class);
        when(comprobante.codigo()).thenReturn("PG-000008");
        when(comprobante.getEstado()).thenReturn(EstadoComprobante.RECIBIDO);
        when(comprobanteService.recibir(any())).thenReturn(new ResultadoRecepcion.Registrado(comprobante));

        processor.process(imagen("image", "image/jpeg"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.BIENVENIDA);
        verify(whatsAppClient).sendText(eq(TELEFONO), contains("PG-000008"));
    }

    private static Message texto(String cuerpo) {
        return new Message("wamid.T", "51987654321", null, "1760425200", "text", new Text(cuerpo), null, null);
    }

    @Test
    void respondeConCodigoCuandoSeRegistraLaImagen() {
        Comprobante comprobante = mock(Comprobante.class);
        when(comprobante.codigo()).thenReturn("PG-000007");
        when(comprobante.getEstado()).thenReturn(EstadoComprobante.RECIBIDO);
        when(comprobanteService.recibir(any())).thenReturn(new ResultadoRecepcion.Registrado(comprobante));

        processor.process(imagen("image", "image/jpeg"), "Rosa");

        verify(whatsAppClient).sendText(eq(TELEFONO), contains("PG-000007"));
    }

    @Test
    void aceptaImagenReenviadaComoDocumento() {
        when(comprobanteService.recibir(any())).thenReturn(new ResultadoRecepcion.Duplicado());

        processor.process(imagen("document", "image/png"), null);

        verify(comprobanteService).recibir(any());
        verify(whatsAppClient, never()).sendText(any(), any());
    }

    @Test
    void enviaBienvenidaAnteUnTexto() {
        var texto = new Message("wamid.T", "51987654321", null, "1760425200", "text", new Text("hola"), null, null);

        processor.process(texto, null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.BIENVENIDA);
        verify(comprobanteService, never()).recibir(any());
    }

    @Test
    void respondeAUsuarioSinTelefonoUsandoSuIdentificador() {
        var texto = new Message("wamid.U", null, "PE.1234567890123456", "1760425200", "text", new Text("hola"), null, null);

        processor.process(texto, null);

        verify(whatsAppClient).sendText(new Destinatario(null, "PE.1234567890123456"), Mensajes.BIENVENIDA);
    }

    @Test
    void registraImagenDeUsuarioSinTelefono() {
        when(comprobanteService.recibir(any())).thenReturn(new ResultadoRecepcion.Duplicado());
        var media = new Media("MEDIA1", "image/jpeg", "x", null, null);
        var imagen = new Message("wamid.UI", null, "PE.1234567890123456", "1760425200", "image", null, media, null);

        processor.process(imagen, "Johao");

        verify(comprobanteService).recibir(argThat((SolicitudRecepcion s) ->
                s.telefono() == null && "PE.1234567890123456".equals(s.userId())));
    }

    @Test
    void ignoraMensajeSinRemitente() {
        var texto = new Message("wamid.N", null, null, "1760425200", "text", new Text("hola"), null, null);

        processor.process(texto, null);

        verify(whatsAppClient, never()).sendText(any(), any());
    }

    @Test
    void avisaCuandoElTipoNoEsSoportado() {
        var audio = new Message("wamid.A", "51987654321", null, "1760425200", "audio", null, null, null);

        processor.process(audio, null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.TIPO_NO_SOPORTADO);
    }

    @Test
    void pideReenvioSiFallaLaRecepcion() {
        when(comprobanteService.recibir(any())).thenReturn(new ResultadoRecepcion.Fallido(mock(Comprobante.class)));

        processor.process(imagen("image", "image/jpeg"), null);

        verify(whatsAppClient).sendText(TELEFONO, Mensajes.ERROR_RECEPCION);
    }

    private static Message imagen(String type, String mime) {
        var media = new Media("MEDIA1", mime, "x", null, null);
        return "image".equals(type)
                ? new Message("wamid.I", "51987654321", null, "1760425200", type, null, media, null)
                : new Message("wamid.D", "51987654321", null, "1760425200", type, null, null, media);
    }
}
