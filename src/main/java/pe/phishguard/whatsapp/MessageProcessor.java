package pe.phishguard.whatsapp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;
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
import java.util.List;

/**
 * Decide qué hacer con cada mensaje entrante y responde al trabajador.
 */
@Component
public class MessageProcessor {

    private static final Logger log = LoggerFactory.getLogger(MessageProcessor.class);

    private static final int PALABRAS_MINIMAS_MENSAJE = 4;
    /** Límite de Meta para el cuerpo de un mensaje con botones o lista. */
    static final int MAX_CUERPO_INTERACTIVO = 1024;
    static final String USUARIO_BOT = "bot-whatsapp";
    static final String ACCION_BLOQUEADA = "SOLICITUD_BLOQUEADA";
    private static final int MAX_DETALLE_AUDITORIA = 300;

    private static final List<Opcion> TRAS_COMPROBANTE = List.of(Opcion.COMPROBANTE, Opcion.MENU);
    private static final List<Opcion> TRAS_CONSULTA = List.of(Opcion.MENSAJE, Opcion.MENU);
    private static final List<Opcion> SOLO_MENU = List.of(Opcion.MENU);

    private final ComprobanteService comprobanteService;
    private final WhatsAppClient whatsAppClient;
    private final ContactoService contactoService;
    private final ConsultaService consultaService;
    private final ConsultaEstado consultaEstado;
    private final AuditoriaService auditoriaService;

    public MessageProcessor(ComprobanteService comprobanteService, WhatsAppClient whatsAppClient,
                            ContactoService contactoService, ConsultaService consultaService,
                            ConsultaEstado consultaEstado, AuditoriaService auditoriaService) {
        this.comprobanteService = comprobanteService;
        this.whatsAppClient = whatsAppClient;
        this.contactoService = contactoService;
        this.consultaService = consultaService;
        this.consultaEstado = consultaEstado;
        this.auditoriaService = auditoriaService;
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
                    mostrarMenu(remitente, Mensajes.bienvenida(nombreRemitente));
                }
                recibirComprobante(message, media, remitente, nombreRemitente);
            } else if ("text".equals(message.type())) {
                responderTexto(message, remitente, nombreRemitente, primerContacto);
            } else if ("interactive".equals(message.type())) {
                responderOpcion(message, remitente, nombreRemitente);
            } else {
                mostrarMenu(remitente, primerContacto ? Mensajes.bienvenida(nombreRemitente) : Mensajes.TIPO_NO_SOPORTADO);
            }
        } catch (RuntimeException e) {
            log.error("Error procesando el mensaje {}", message.id(), e);
        }
    }

    /** El usuario tocó un botón o una opción del menú. Un id desconocido se trata como un pedido de menú. */
    private void responderOpcion(Message message, Destinatario remitente, String nombreRemitente) {
        String id = message.interactive() == null ? null : message.interactive().idElegido();
        Opcion opcion = Opcion.desdeId(id).orElse(Opcion.MENU);
        switch (opcion) {
            case COMPROBANTE -> responder(remitente, Mensajes.pedirComprobante());
            case MENSAJE -> responder(remitente, Mensajes.PEDIR_MENSAJE);
            case VALIDAR -> responderConBotones(remitente, Mensajes.GUIA_VALIDACION, TRAS_COMPROBANTE);
            case CODIGO -> responder(remitente, Mensajes.PEDIR_CODIGO);
            case PRIVACIDAD -> responderConBotones(remitente, Mensajes.PRIVACIDAD, SOLO_MENU);
            case MENU -> mostrarMenu(remitente, Mensajes.MENU);
        }
    }

    private void responderTexto(Message message, Destinatario remitente, String nombreRemitente,
                                boolean primerContacto) {
        String texto = message.text() == null ? "" : message.text().body();
        var codigo = ClasificadorTexto.codigoConsultado(texto);
        if (codigo.isPresent()) {
            responderConBotones(remitente, consultaEstado.responder(codigo.get(), remitente), SOLO_MENU);
            return;
        }
        var intencion = ClasificadorTexto.clasificar(texto);
        switch (intencion) {
            case SALUDO_O_AYUDA -> {
                mostrarMenu(remitente, Mensajes.bienvenida(nombreRemitente));
                return;
            }
            case GUIA_VALIDACION -> {
                responderConBotones(remitente, Mensajes.GUIA_VALIDACION, TRAS_COMPROBANTE);
                return;
            }
            case SOLICITUD_NO_PERMITIDA -> {
                registrarIntentoBloqueado(remitente, texto);
                mostrarMenu(remitente, Mensajes.SOLICITUD_NO_PERMITIDA);
                return;
            }
            case SOBRE_EL_BOT -> {
                mostrarMenu(remitente, Mensajes.SOBRE_EL_BOT);
                return;
            }
            case FUERA_DE_TEMA -> {
                mostrarMenu(remitente, Mensajes.FUERA_DE_TEMA);
                return;
            }
            default -> {
            }
        }
        if (primerContacto) {
            mostrarMenu(remitente, Mensajes.bienvenida(nombreRemitente));
        }
        if (intencion == ClasificadorTexto.Intencion.CORTESIA) {
            if (!primerContacto) {
                responder(remitente, Mensajes.CORTESIA);
            }
        } else if (esConsulta(texto)) {
            consultaService.registrarTexto(message.id(), remitente.telefono(), remitente.userId(), nombreRemitente,
                            instante(message.timestamp()), texto)
                    .ifPresentOrElse(c -> responderConBotones(remitente, Mensajes.consultaRegistrada(c), TRAS_CONSULTA),
                            () -> log.info("Mensaje {} ya procesado; se ignora", message.id()));
        } else if (!primerContacto) {
            mostrarMenu(remitente, Mensajes.NO_ENTENDIDO);
        }
    }

    /**
     * Queda en la auditoría del panel para que el responsable vea quién intentó manipular al bot.
     * Solo se guarda el teléfono enmascarado y el inicio del texto.
     */
    private void registrarIntentoBloqueado(Destinatario remitente, String texto) {
        log.warn("Solicitud no permitida de {}: se rechaza", remitente.enmascarado());
        try {
            String detalle = texto.strip();
            if (detalle.length() > MAX_DETALLE_AUDITORIA) {
                detalle = detalle.substring(0, MAX_DETALLE_AUDITORIA) + "…";
            }
            auditoriaService.registrarComo(USUARIO_BOT, CategoriaAuditoria.BOT, ACCION_BLOQUEADA,
                    remitente.enmascarado(), detalle);
        } catch (RuntimeException e) {
            log.error("No se pudo registrar en la auditoría el intento de {}: {}", remitente.enmascarado(), e.getMessage());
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
                            .ifPresent(c -> responderConBotones(remitente, Mensajes.consultaRegistrada(c), TRAS_CONSULTA));
            case ResultadoRecepcion.Registrado r ->
                    responderConBotones(remitente, Mensajes.comprobanteRegistrado(r.comprobante()), TRAS_COMPROBANTE);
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

    /** Texto con el botón "Ver opciones" que abre el menú. Si la lista no se puede enviar, va como texto. */
    private void mostrarMenu(Destinatario destinatario, String cuerpo) {
        try {
            whatsAppClient.sendList(destinatario, cuerpo, Mensajes.BOTON_MENU, Opcion.MENU_PRINCIPAL);
            log.info("Menú enviado a {}", destinatario.enmascarado());
        } catch (RuntimeException e) {
            log.warn("No se pudo enviar el menú a {}; se envía como texto: {}", destinatario.enmascarado(), e.getMessage());
            responder(destinatario, cuerpo.replace("Toca *Ver opciones*", "Escribe *ayuda*")
                    .replace("toca *Ver opciones*", "escribe *ayuda*"));
        }
    }

    /**
     * Respuesta con botones debajo. Si el texto supera el límite de Meta, va primero el texto y luego los botones
     * con una pregunta corta. Si los botones fallan, el usuario igual recibe la respuesta.
     */
    private void responderConBotones(Destinatario destinatario, String texto, List<Opcion> botones) {
        boolean cabe = texto.length() <= MAX_CUERPO_INTERACTIVO;
        if (!cabe && !responder(destinatario, texto)) {
            return;
        }
        try {
            whatsAppClient.sendButtons(destinatario, cabe ? texto : Mensajes.QUE_HACER_AHORA, botones);
            log.info("Respuesta con botones enviada a {}", destinatario.enmascarado());
        } catch (RuntimeException e) {
            log.warn("No se pudieron enviar los botones a {}: {}", destinatario.enmascarado(), e.getMessage());
            if (cabe) {
                responder(destinatario, texto);
            }
        }
    }

    private boolean responder(Destinatario destinatario, String texto) {
        try {
            whatsAppClient.sendText(destinatario, texto);
            log.info("Respuesta enviada a {}", destinatario.enmascarado());
            return true;
        } catch (RuntimeException e) {
            log.error("No se pudo responder a {}: {}", destinatario.enmascarado(), e.getMessage());
            return false;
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
