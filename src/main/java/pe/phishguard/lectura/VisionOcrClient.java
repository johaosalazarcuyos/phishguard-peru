package pe.phishguard.lectura;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import pe.phishguard.config.HttpClientes;

import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * OCR con Google Cloud Vision (TEXT_DETECTION) por REST.
 * Referencia: https://cloud.google.com/vision/docs/ocr
 */
@Component
public class VisionOcrClient implements OcrClient {

    private static final String URL = "https://vision.googleapis.com/v1/images:annotate";

    private final String apiKey;
    private final RestClient restClient = HttpClientes.builder().build();

    public VisionOcrClient(@Value("${google.vision.api-key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public String nombre() {
        return "vision";
    }

    @Override
    public boolean estaConfigurado() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String detectarTexto(byte[] imagen, String mimeType) {
        var request = Map.of("requests", List.of(Map.of(
                "image", Map.of("content", Base64.getEncoder().encodeToString(imagen)),
                "features", List.of(Map.of("type", "TEXT_DETECTION")),
                "imageContext", Map.of("languageHints", List.of("es")))));

        VisionResponse response = restClient.post()
                .uri(URL + "?key={key}", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(VisionResponse.class);

        if (response == null || response.responses() == null || response.responses().isEmpty()) {
            throw new IllegalStateException("Vision no devolvió respuesta");
        }
        AnnotateResponse r = response.responses().getFirst();
        if (r.error() != null && r.error().message() != null) {
            throw new IllegalStateException("Vision: " + r.error().message());
        }
        return r.fullTextAnnotation() == null || r.fullTextAnnotation().text() == null
                ? "" : r.fullTextAnnotation().text();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record VisionResponse(List<AnnotateResponse> responses) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AnnotateResponse(FullText fullTextAnnotation, Status error) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record FullText(String text) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Status(Integer code, String message) {
    }
}
