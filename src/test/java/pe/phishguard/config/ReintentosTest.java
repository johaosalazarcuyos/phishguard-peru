package pe.phishguard.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReintentosTest {

    private final List<Duration> esperas = new ArrayList<>();
    private final Reintentos reintentos = new Reintentos(3, Duration.ofMillis(100), esperas::add);

    @Test
    void reintentaFallasTemporalesConEsperaCreciente() {
        var llamadas = new AtomicInteger();

        String resultado = reintentos.ejecutar("prueba", () -> {
            if (llamadas.incrementAndGet() < 3) {
                throw new ResourceAccessException("timeout");
            }
            return "ok";
        });

        assertThat(resultado).isEqualTo("ok");
        assertThat(llamadas).hasValue(3);
        assertThat(esperas).containsExactly(Duration.ofMillis(100), Duration.ofMillis(200));
    }

    @Test
    void reintentaErrores5xxY429() {
        assertThat(Reintentos.esTemporal(HttpServerErrorException.create(HttpStatus.BAD_GATEWAY, "", HttpHeaders.EMPTY, null, null)))
                .isTrue();
        assertThat(Reintentos.esTemporal(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "", HttpHeaders.EMPTY, null, null)))
                .isTrue();
    }

    @Test
    void noReintentaErroresPermanentes() {
        var llamadas = new AtomicInteger();

        assertThatThrownBy(() -> reintentos.ejecutar("prueba", () -> {
            llamadas.incrementAndGet();
            throw HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "token", HttpHeaders.EMPTY, null, null);
        })).isInstanceOf(HttpClientErrorException.Unauthorized.class);

        assertThat(llamadas).hasValue(1);
        assertThat(esperas).isEmpty();
    }

    @Test
    void seRindeTrasElUltimoIntento() {
        var llamadas = new AtomicInteger();

        assertThatThrownBy(() -> reintentos.ejecutar("prueba", () -> {
            llamadas.incrementAndGet();
            throw new ResourceAccessException("caído");
        })).isInstanceOf(ResourceAccessException.class);

        assertThat(llamadas).hasValue(3);
    }
}
