package pe.phishguard.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * HU-04: reintenta llamadas a servicios externos ante fallas temporales (red, 5xx, 429), con espera creciente.
 * Los errores permanentes (token inválido, solicitud mal formada) se propagan de inmediato.
 */
@Component
public class Reintentos {

    private static final Logger log = LoggerFactory.getLogger(Reintentos.class);

    /** Permite probar sin esperar de verdad. */
    @FunctionalInterface
    public interface Esperador {
        void esperar(Duration duracion) throws InterruptedException;
    }

    private final int intentos;
    private final Duration esperaInicial;
    private final Esperador esperador;

    @Autowired
    public Reintentos(@Value("${phishguard.reintentos.intentos:3}") int intentos,
                      @Value("${phishguard.reintentos.espera-ms:700}") long esperaMs) {
        this(intentos, Duration.ofMillis(esperaMs), d -> Thread.sleep(d));
    }

    public Reintentos(int intentos, Duration esperaInicial, Esperador esperador) {
        this.intentos = Math.max(1, intentos);
        this.esperaInicial = esperaInicial;
        this.esperador = esperador;
    }

    public <T> T ejecutar(String operacion, Supplier<T> accion) {
        Duration espera = esperaInicial;
        for (int intento = 1; ; intento++) {
            try {
                return accion.get();
            } catch (RuntimeException e) {
                if (intento >= intentos || !esTemporal(e)) {
                    throw e;
                }
                log.warn("{}: falla temporal (intento {}/{}): {}. Reintentando en {} ms",
                        operacion, intento, intentos, e.getMessage(), espera.toMillis());
                try {
                    esperador.esperar(espera);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
                espera = espera.multipliedBy(2);
            }
        }
    }

    public void ejecutar(String operacion, Runnable accion) {
        ejecutar(operacion, () -> {
            accion.run();
            return null;
        });
    }

    static boolean esTemporal(RuntimeException e) {
        return e instanceof ResourceAccessException
                || e instanceof HttpServerErrorException
                || e instanceof HttpClientErrorException.TooManyRequests;
    }
}
