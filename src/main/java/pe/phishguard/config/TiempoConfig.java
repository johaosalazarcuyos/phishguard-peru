package pe.phishguard.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TiempoConfig {

    public static final ZoneId ZONA_PERU = ZoneId.of("America/Lima");

    /** Reloj inyectable para poder probar reglas que dependen de la fecha y hora actuales. */
    @Bean
    public Clock clock() {
        return Clock.system(ZONA_PERU);
    }
}
