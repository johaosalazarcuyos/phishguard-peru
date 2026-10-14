package pe.phishguard.lectura;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import pe.phishguard.config.HttpClientes;

import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

/**
 * OCR con OCR.space (plan gratuito: 25 000 solicitudes/mes, imágenes de hasta 1 MB). Alternativa sin tarjeta
 * mientras no esté disponible Google Cloud Vision. Las imágenes las procesa un tercero: usar solo comprobantes
 * ficticios o anonimizados. Referencia: https://ocr.space/OCRAPI
 */
@Component
public class OcrSpaceClient implements OcrClient {

    private static final String URL = "https://api.ocr.space/parse/image";

    private final String apiKey;
    private final RestClient restClient = HttpClientes.builder().build();

    public OcrSpaceClient(@Value("${ocrspace.api-key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public String nombre() {
        return "ocrspace";
    }

    @Override
    public boolean estaConfigurado() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String detectarTexto(byte[] imagen, String mimeType) {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("base64Image", "data:%s;base64,%s".formatted(mimeType, Base64.getEncoder().encodeToString(imagen)));
        form.add("language", "auto");
        form.add("OCREngine", "2");
        form.add("scale", "true");

        Respuesta respuesta = restClient.post()
                .uri(URL)
                .header("apikey", apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(Respuesta.class);

        if (respuesta == null) {
            throw new IllegalStateException("OCR.space no devolvió respuesta");
        }
        if (respuesta.errored() || respuesta.parsedResults() == null) {
            throw new IllegalStateException("OCR.space: " + respuesta.errorMessage());
        }
        return respuesta.parsedResults().stream()
                .map(r -> r.parsedText() == null ? "" : r.parsedText())
                .collect(Collectors.joining("\n"));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(
            @JsonProperty("ParsedResults") List<Resultado> parsedResults,
            @JsonProperty("IsErroredOnProcessing") boolean errored,
            @JsonProperty("ErrorMessage") Object errorMessage) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Resultado(@JsonProperty("ParsedText") String parsedText) {
    }
}
