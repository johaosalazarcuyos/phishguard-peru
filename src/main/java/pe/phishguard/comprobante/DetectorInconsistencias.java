package pe.phishguard.comprobante;

import org.springframework.stereotype.Component;
import pe.phishguard.config.TiempoConfig;
import pe.phishguard.lectura.Billetera;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * HU-06: busca inconsistencias de formato y datos en un comprobante ya leído por OCR.
 */
@Component
public class DetectorInconsistencias {

    /** Margen por relojes desajustados entre el celular del cliente y el servidor. */
    private static final Duration TOLERANCIA_FUTURO = Duration.ofMinutes(10);
    /** Un pago presentado en caja debería ser de hoy; se tolera ayer por ventas cerca de medianoche. */
    private static final int DIAS_ANTIGUEDAD = 1;
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM h:mm a", Locale.forLanguageTag("es-PE")).withZone(TiempoConfig.ZONA_PERU);

    private final ComprobanteRepository repository;
    private final Clock clock;

    public DetectorInconsistencias(ComprobanteRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public List<Senal> detectar(Comprobante c) {
        var senales = new ArrayList<Senal>();
        operacionRepetida(c, senales);
        imagenRepetida(c, senales);
        fechas(c, senales);
        monto(c, senales);
        codigoSeguridad(c, senales);
        return senales;
    }

    private void operacionRepetida(Comprobante c, List<Senal> senales) {
        if (c.getNumeroOperacion() == null || c.getBilletera() == null) {
            return;
        }
        repository.findFirstByBilleteraAndNumeroOperacionAndIdNotOrderByIdAsc(
                        c.getBilletera(), c.getNumeroOperacion(), c.getId())
                .ifPresent(anterior -> senales.add(new Senal(Senal.Tipo.OPERACION_REPETIDA,
                        "Este N.° de operación ya se registró antes (%s, enviado el %s). Podría ser un comprobante reutilizado."
                                .formatted(anterior.codigo(), FECHA_HORA.format(anterior.getRecibidoEn())))));
    }

    private void imagenRepetida(Comprobante c, List<Senal> senales) {
        if (c.getSha256() == null) {
            return;
        }
        repository.findFirstBySha256AndIdNotOrderByIdAsc(c.getSha256(), c.getId())
                .ifPresent(anterior -> senales.add(new Senal(Senal.Tipo.IMAGEN_REPETIDA,
                        "Esta misma imagen ya se envió antes (%s, el %s)."
                                .formatted(anterior.codigo(), FECHA_HORA.format(anterior.getRecibidoEn())))));
    }

    private void fechas(Comprobante c, List<Senal> senales) {
        LocalDate fecha = c.getFechaOperacion();
        if (fecha == null) {
            return;
        }
        LocalDateTime ahora = LocalDateTime.now(clock.withZone(TiempoConfig.ZONA_PERU));
        LocalDateTime momento = fecha.atTime(c.getHoraOperacion() != null ? c.getHoraOperacion() : LocalTime.MIDNIGHT);
        if (momento.isAfter(ahora.plus(TOLERANCIA_FUTURO))) {
            senales.add(new Senal(Senal.Tipo.FECHA_FUTURA,
                    "La fecha u hora del comprobante es posterior a la actual."));
            return;
        }
        long dias = ChronoUnit.DAYS.between(fecha, ahora.toLocalDate());
        if (dias > DIAS_ANTIGUEDAD) {
            senales.add(new Senal(Senal.Tipo.COMPROBANTE_ANTIGUO,
                    "El comprobante es de hace %d días; un pago recién hecho debería ser de hoy.".formatted(dias)));
        }
    }

    private static void monto(Comprobante c, List<Senal> senales) {
        BigDecimal monto = c.getMonto();
        if (monto != null && (monto.signum() <= 0 || monto.stripTrailingZeros().scale() > 2)) {
            senales.add(new Senal(Senal.Tipo.MONTO_INVALIDO, "El monto que se ve en la imagen no es válido."));
        }
    }

    /**
     * Solo si la lectura fue buena y la etiqueta tampoco aparece: si se ve "CÓDIGO DE SEGURIDAD" pero no sus dígitos,
     * es un problema de nitidez de la imagen, no una señal sobre el comprobante.
     */
    private static void codigoSeguridad(Comprobante c, List<Senal> senales) {
        if (c.getBilletera() == Billetera.YAPE && c.getEstado() == EstadoComprobante.LEIDO
                && c.getCodigoSeguridad() == null && !mencionaCodigoDeSeguridad(c.getTextoOcr())) {
            senales.add(new Senal(Senal.Tipo.SIN_CODIGO_SEGURIDAD,
                    "No se ve el código de seguridad de 3 dígitos que suelen mostrar los comprobantes de Yape."));
        }
    }

    private static boolean mencionaCodigoDeSeguridad(String texto) {
        if (texto == null) {
            return false;
        }
        String t = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return t.contains("codigo de seguridad");
    }
}
