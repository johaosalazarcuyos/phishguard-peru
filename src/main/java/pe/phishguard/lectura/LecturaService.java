package pe.phishguard.lectura;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pe.phishguard.config.Reintentos;

import java.util.List;
import java.util.Optional;

/**
 * HU-05: lee el texto del comprobante y extrae sus datos visibles.
 */
@Service
public class LecturaService {

    private static final Logger log = LoggerFactory.getLogger(LecturaService.class);

    private final OcrClient ocr;
    private final ComprobanteParser parser;
    private final Reintentos reintentos;

    public LecturaService(List<OcrClient> proveedores, ComprobanteParser parser, Reintentos reintentos,
                          @Value("${phishguard.ocr.proveedor:vision}") String proveedor) {
        this.ocr = proveedores.stream()
                .filter(p -> p.nombre().equalsIgnoreCase(proveedor.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Proveedor de OCR desconocido: " + proveedor
                        + ". Opciones: " + proveedores.stream().map(OcrClient::nombre).toList()));
        this.parser = parser;
        this.reintentos = reintentos;
        log.info("OCR: proveedor '{}' ({})", ocr.nombre(), ocr.estaConfigurado() ? "configurado" : "sin clave");
    }

    /** Vacío si el OCR no está configurado o falla; la recepción del comprobante no depende de esto. */
    public Optional<Lectura> leer(byte[] imagen, String mimeType) {
        if (!ocr.estaConfigurado()) {
            return Optional.empty();
        }
        try {
            String texto = reintentos.ejecutar("OCR (" + ocr.nombre() + ")", () -> ocr.detectarTexto(imagen, mimeType));
            return Optional.of(new Lectura(texto, parser.parse(texto)));
        } catch (RuntimeException e) {
            log.error("Falló el OCR ({}) del comprobante: {}", ocr.nombre(), e.getMessage());
            return Optional.empty();
        }
    }

    public record Lectura(String texto, DatosComprobante datos) {
    }
}
