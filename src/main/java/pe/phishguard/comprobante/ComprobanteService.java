package pe.phishguard.comprobante;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import pe.phishguard.config.StorageProperties;
import pe.phishguard.lectura.LecturaService;
import pe.phishguard.whatsapp.WhatsAppClient;
import pe.phishguard.whatsapp.WhatsAppClient.DownloadedMedia;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;

@Service
public class ComprobanteService {

    private static final Logger log = LoggerFactory.getLogger(ComprobanteService.class);
    private static final Set<String> TIPOS_PERMITIDOS = Set.of("image/jpeg", "image/png", "image/webp");

    private final ComprobanteRepository repository;
    private final WhatsAppClient whatsAppClient;
    private final ArchivoStorage storage;
    private final LecturaService lecturaService;
    private final DetectorInconsistencias detector;
    private final long maxBytes;

    public ComprobanteService(ComprobanteRepository repository, WhatsAppClient whatsAppClient,
                              ArchivoStorage storage, LecturaService lecturaService,
                              DetectorInconsistencias detector, StorageProperties props) {
        this.repository = repository;
        this.whatsAppClient = whatsAppClient;
        this.storage = storage;
        this.lecturaService = lecturaService;
        this.detector = detector;
        this.maxBytes = props.maxImageBytes();
    }

    public ResultadoRecepcion recibir(SolicitudRecepcion solicitud) {
        if (repository.existsByWaMessageId(solicitud.waMessageId())) {
            return new ResultadoRecepcion.Duplicado();
        }
        Comprobante comprobante;
        try {
            comprobante = repository.save(new Comprobante(solicitud.waMessageId(), solicitud.telefono(),
                    solicitud.userId(), solicitud.nombreRemitente(), solicitud.recibidoEn(), solicitud.leyenda()));
        } catch (DataIntegrityViolationException e) {
            // Dos reintentos simultáneos de Meta: el otro ya lo registró. Cualquier otra violación es un error real.
            if (repository.existsByWaMessageId(solicitud.waMessageId())) {
                return new ResultadoRecepcion.Duplicado();
            }
            throw e;
        }

        DownloadedMedia media;
        try {
            media = whatsAppClient.downloadMedia(solicitud.mediaId());
        } catch (RuntimeException e) {
            log.error("No se pudo descargar el archivo del mensaje {}", solicitud.waMessageId(), e);
            comprobante.marcarError("Descarga fallida: " + e.getMessage());
            return new ResultadoRecepcion.Fallido(repository.save(comprobante));
        }

        String mimeType = media.mimeType() != null ? media.mimeType() : solicitud.mimeType();
        byte[] contenido = media.content();
        if (contenido == null || contenido.length == 0 || contenido.length > maxBytes
                || mimeType == null || !TIPOS_PERMITIDOS.contains(mimeType)) {
            comprobante.marcarError("Archivo no válido: tipo=%s, bytes=%d"
                    .formatted(mimeType, contenido == null ? 0 : contenido.length));
            return new ResultadoRecepcion.ArchivoInvalido(repository.save(comprobante));
        }

        try {
            String ruta = storage.guardar(contenido, mimeType);
            comprobante.registrarArchivo(mimeType, contenido.length, sha256(contenido), ruta);
        } catch (RuntimeException e) {
            log.error("No se pudo guardar el comprobante {}", comprobante.getId(), e);
            comprobante.marcarError("Guardado fallido: " + e.getMessage());
            return new ResultadoRecepcion.Fallido(repository.save(comprobante));
        }
        lecturaService.leer(contenido, mimeType).ifPresent(l -> comprobante.registrarLectura(l.texto(), l.datos()));
        if (comprobante.getEstado() != EstadoComprobante.NO_ES_COMPROBANTE) {
            comprobante.registrarSenales(detector.detectar(comprobante));
        }
        return new ResultadoRecepcion.Registrado(repository.save(comprobante));
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record SolicitudRecepcion(
            String waMessageId,
            String telefono,
            String userId,
            String nombreRemitente,
            Instant recibidoEn,
            String mediaId,
            String mimeType,
            String leyenda) {
    }
}
