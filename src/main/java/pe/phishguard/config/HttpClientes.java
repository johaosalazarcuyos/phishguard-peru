package pe.phishguard.config;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Clientes HTTP con tiempos máximos: sin ellos, un servicio externo que no responde dejaría la consulta colgada.
 */
public final class HttpClientes {

    private static final Duration CONEXION = Duration.ofSeconds(5);
    private static final Duration LECTURA = Duration.ofSeconds(25);

    private HttpClientes() {
    }

    public static RestClient.Builder builder() {
        var http = HttpClient.newBuilder()
                .connectTimeout(CONEXION)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(LECTURA);
        return RestClient.builder().requestFactory(factory);
    }
}
