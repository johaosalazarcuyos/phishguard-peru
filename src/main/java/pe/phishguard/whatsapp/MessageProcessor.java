package pe.phishguard.whatsapp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import pe.phishguard.comprobante.ComprobanteService;
import pe.phishguard.comprobante.ComprobanteService.SolicitudRecepcion;
import pe.phishguard.comprobante.ResultadoRecepcion;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.consulta.ConsultaService;
import pe.phishguard.lectura.ExtractorEnlaces;
import pe.phishguard.contacto.ContactoService;
import pe.phishguard.whatsapp.dto.WebhookPayload.Media;
import pe.phishguard.whatsapp.dto.WebhookPayload.Message;

import java.time.Instant;

/**
 * Decide qué hacer con cada mensaje entrante y responde al trabajador.
 */
@Component
public class MessageProcessor {

    private static final Logger log = LoggerFactory.getLogger(MessageProcessor.class);

    private static final int PALABRAS_MINIMAS_MENSAJE = 4;

    private final ComprobanteService comprobanteService;
    private final WhatsAppClient whatsAppClient;
    private final ContactoService contactoService;
    private final ConsultaService consultaService;
    private final ConsultaEstado consultaEstado;

    public MessageProcessor(ComprobanteService comprobanteService, WhatsAppClient whatsAppClient,
                            ContactoService contactoService, ConsultaService consultaService,
                            ConsultaEstado consultaEstado) {
        this.comprobanteService = comprobanteService;
        this.whatsAppClient = whatsAppClient;
        this.contactoService = contactoService;
        this.consultaService = consultaService;
        this.consultaEstado = consultaEstado;
    }

    @Async
    public void process(Message message, String nombreRemitente) {
        Destinatario remitente = new Destinatario(message.from(), message.fromUserId());
        log.info("Mensaje {} recibido: tipo={}, remitente={}", message.id(), message.type(), remitente.enmascarado());
        if (!remitente.esValido()) {
            log.warn("Mensaje {} sin teléfono ni identificador de usuario; se ignora", message.id());
            return;
        }
        marcarLeido(message.id());
        try {
            boolean primerContacto = contactoService.registrar(remitente.clave());
            Media media = imagenDe(message);
            if (media != null) {
                if (primerContacto) {
                    responder(remitente, Mensajes.BIENVENIDA);
                }
                recibirComprobante(message, media, remitente, nombreRemitente);
            } else if ("text".equals(message.type())) {
                responderTexto(message, remitente, nombreRemitente, primerContacto);
            } else {
                responder(remitente, primerContacto ? Mensajes.BIENVENIDA : Mensajes.TIPO_NO_SOPORTADO);
            }
        } catch (RuntimeException e) {
            log.error("Error procesando el mensaje {}", message.id(), e);
        }
    }

    private void responderTexto(Message message, Destinatario remitente, String nombreRemitente,
                                boolean primerContacto) {
        String texto = message.text() == null ? "" : message.text().body();
        var codigo = ClasificadorTexto.codigoConsultado(texto);
        if (codigo.isPresent()) {
            responder(remitente, consultaEstado.responder(codigo.get(), remitente));
            return;
        }
        var intencion = ClasificadorTexto.clasificar(texto);
        if (intencion == ClasificadorTexto.Intencion.SALUDO_O_AYUDA) {
            responder(remitente, Mensajes.BIENVENIDA);
            return;
        }
        if (intencion == ClasificadorTexto.Intencion.GUIA_VALIDACION) {
            responder(remitente, Mensajes.GUIA_VALIDACION);
            return;
        }
        if (primerContacto) {
            responder(remitente, Mensajes.BIENVENIDA);
        }
        if (intencion == ClasificadorTexto.Intencion.CORTESIA) {
            if (!primerContacto) {
                responder(remitente, Mensajes.CORTESIA);
            }
        } else if (esConsulta(texto)) {
            consultaService.registrarTexto(message.id(), remitente.telefono(), remitente.userId(), nombreRemitente,
                            instante(message.timestamp()), texto)
                    .ifPresentOrElse(c -> responder(remitente, Mensajes.consultaRegistrada(c)),
                            () -> log.info("Mensaje {} ya procesado; se ignora", message.id()));
        } else if (!primerContacto) {
            responder(remitente, Mensajes.NO_ENTENDIDO);
        }
    }

    /** Un enlace siempre se registra; un texto sin enlace, solo si tiene contenido suficiente para revisarlo. */
    private static boolean esConsulta(String texto) {
        return ExtractorEnlaces.contieneEnlace(texto) || texto.trim().split("\\s+").length >= PALABRAS_MINIMAS_MENSAJE;
    }

    private void recibirComprobante(Message message, Media media, Destinatario remitente, String nombreRemitente) {
        var solicitud = new SolicitudRecepcion(message.id(), remitente.telefono(), remitente.userId(), nombreRemitente,
                instante(message.timestamp()), media.id(), media.mimeType(), media.caption());
        ResultadoRecepcion resultado = comprobanteService.recibir(solicitud);
        switch (resultado) {
            case ResultadoRecepcion.Duplicado d -> log.info("Mensaje {} ya procesado; se ignora", message.id());
            case ResultadoRecepcion.Registrado r when r.comprobante().getEstado() == EstadoComprobante.NO_ES_COMPROBANTE ->
                    consultaService.registrarCaptura(r.comprobante())
                            .ifPresent(c -> responder(remitente, Mensajes.consultaRegistrada(c)));
            case ResultadoRecepcion.Registrado r ->
                    responder(remitente, Mensajes.comprobanteRegistrado(r.comprobante()));
            case ResultadoRecepcion.ArchivoInvalido a -> responder(remitente, Mensajes.ARCHIVO_INVALIDO);
            case ResultadoRecepcion.Fallido f -> responder(remitente, Mensajes.ERROR_RECEPCION);
        }
    }

    /** Una imagen puede llegar como "image" o reenviada como documento con tipo image/*. */
    private static Media imagenDe(Message message) {
        if ("image".equals(message.type())) {
            return message.image();
        }
        if ("document".equals(message.type()) && message.document() != null
                && message.document().mimeType() != null && message.document().mimeType().startsWith("image/")) {
            return message.document();
        }
        return null;
    }

    /** "Visto" y "escribiendo…" mientras se procesa (HU-04). Es solo informativo: si falla, se sigue. */
    private void marcarLeido(String messageId) {
        try {
            whatsAppClient.marcarLeidoYEscribiendo(messageId);
        } catch (RuntimeException e) {
            log.debug("No se pudo marcar como leído el mensaje {}: {}", messageId, e.getMessage());
        }
    }

    private void responder(Destinatario destinatario, String texto) {
        try {
            whatsAppClient.sendText(destinatario, texto);
            log.info("Respuesta enviada a {}", destinatario.enmascarado());
        } catch (RuntimeException e) {
            log.error("No se pudo responder a {}: {}", destinatario.enmascarado(), e.getMessage());
        }
    }

    private static Instant instante(String epochSeconds) {
        try {
            return Instant.ofEpochSecond(Long.parseLong(epochSeconds));
        } catch (NumberFormatException | NullPointerException e) {
            return Instant.now();
        }
    }
}
