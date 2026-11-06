package pe.phishguard.panel;

import org.springframework.stereotype.Component;
import pe.phishguard.config.TiempoConfig;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formatos para las plantillas del panel: {@code ${@formatos.fechaHora(x)}}, siempre en hora de Lima. */
@Component("formatos")
public class Formatos {

    private static final Locale PERU = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", PERU).withZone(TiempoConfig.ZONA_PERU);
    private static final DateTimeFormatter FECHA_HORA_SEGUNDOS =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", PERU).withZone(TiempoConfig.ZONA_PERU);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", PERU);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", PERU);

    public String fechaHora(Instant instante) {
        return instante == null ? "—" : FECHA_HORA.format(instante);
    }

    public String fechaHoraSegundos(Instant instante) {
        return instante == null ? "—" : FECHA_HORA_SEGUNDOS.format(instante);
    }

    public String fecha(LocalDate fecha) {
        return fecha == null ? "—" : FECHA.format(fecha);
    }

    public String hora(LocalTime hora) {
        return hora == null ? "—" : HORA.format(hora);
    }

    public String monto(BigDecimal monto) {
        return monto == null ? "—" : "S/ " + monto.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** Clase CSS del nivel de riesgo. */
    public String claseNivel(Object nivel) {
        return nivel == null ? "nivel-ninguno" : "nivel-" + nivel.toString().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
