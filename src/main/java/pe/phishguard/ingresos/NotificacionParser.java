package pe.phishguard.ingresos;

import pe.phishguard.lectura.Billetera;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reconoce en una notificación del celular un <b>ingreso</b> de Yape o Plin: monto y, si aparece, quién pagó.
 * <p>
 * Se interpreta en el servidor (no en la app) para poder ajustar los formatos sin reinstalar nada en el celular.
 * Los pagos que hace el propio negocio ("Yapeaste…", "Enviaste…") se descartan: no son ingresos.
 * Ejemplos reconocidos:
 * <ul>
 *   <li>"Yape! Juan Pérez te envió un pago por S/ 35.00"</li>
 *   <li>"Recibiste un Plin de S/ 80 de María López"</li>
 *   <li>"Te yapearon S/ 12.50"</li>
 * </ul>
 */
public final class NotificacionParser {

    /** Lo que se reconoció en la notificación. {@code pagador} puede ser null. */
    public record IngresoDetectado(Billetera billetera, BigDecimal monto, String pagador) {
    }

    private static final String MONTO = "s/\\.? ?(?<monto>\\d{1,3}(?:[,.]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)";
    private static final String NOMBRE = "(?<pagador>[\\p{L}][\\p{L} .'*-]{1,58}?)";

    private static final List<Pattern> PATRONES = List.of(
            // "Juan Pérez te envió un pago por S/ 35.00", "Juan te yapeó S/ 10"
            Pattern.compile(NOMBRE + " te (?:envio|ha enviado|yapeo|plineo|transfirio|deposito)\\b.{0,30}?" + MONTO),
            // "Recibiste un Plin de S/ 80 de María López"
            Pattern.compile("(?:recibiste|has recibido|te llego|te yapearon|te plinearon|te enviaron)\\b.{0,30}?"
                    + MONTO + "(?: (?:de|desde) " + NOMBRE + "(?:[.,!]|$| el | a | por | con ))?"),
            // "S/ 35.00 de Juan Pérez" junto a la palabra Yape o Plin
            Pattern.compile(MONTO + " (?:de|desde) " + NOMBRE + "(?:[.,!]|$| el | a | por | con )"));

    /** Pagos hechos por el negocio, no ingresos. */
    private static final Pattern SALIDA = Pattern.compile(
            "\\b(yapeaste|plineaste|enviaste|pagaste|transferiste|realizaste|tu pago de|retiraste|cobro de)\\b");

    private NotificacionParser() {
    }

    public static Optional<IngresoDetectado> reconocer(String paquete, String titulo, String texto) {
        // "|" no puede ser parte de un nombre: así el título no se pega al nombre del pagador.
        String original = ((titulo == null ? "" : titulo) + " | " + (texto == null ? "" : texto)).strip();
        String n = normalizar(original);
        Billetera billetera = billetera(paquete, n);
        if (billetera == null || SALIDA.matcher(n).find()) {
            return Optional.empty();
        }
        for (Pattern p : PATRONES) {
            Matcher m = p.matcher(n);
            if (m.find()) {
                Optional<BigDecimal> monto = monto(m.group("monto"));
                if (monto.isEmpty()) {
                    continue;
                }
                String pagador = grupo(m, "pagador");
                return Optional.of(new IngresoDetectado(billetera, monto.get(), pagador == null ? null : nombre(pagador)));
            }
        }
        return Optional.empty();
    }

    /** Yape tiene app propia; Plin llega por la app del banco, así que se reconoce por la palabra. */
    static Billetera billetera(String paquete, String textoNormalizado) {
        String pq = paquete == null ? "" : paquete.toLowerCase(Locale.ROOT);
        if (pq.contains("yape") || textoNormalizado.contains("yape")) {
            return Billetera.YAPE;
        }
        if (textoNormalizado.contains("plin")) {
            return Billetera.PLIN;
        }
        return null;
    }

    /** "1,250.50" → 1250.50; "35,50" → 35.50; "35" → 35.00. */
    static Optional<BigDecimal> monto(String s) {
        if (s == null) {
            return Optional.empty();
        }
        String limpio = s;
        if (limpio.matches(".*[.,]\\d{1,2}$")) {
            int sep = Math.max(limpio.lastIndexOf('.'), limpio.lastIndexOf(','));
            limpio = limpio.substring(0, sep).replaceAll("[.,]", "") + "." + limpio.substring(sep + 1);
        } else {
            limpio = limpio.replaceAll("[.,]", "");
        }
        try {
            BigDecimal valor = new BigDecimal(limpio).setScale(2, java.math.RoundingMode.HALF_UP);
            return valor.signum() > 0 && valor.compareTo(new BigDecimal("100000")) < 0 ? Optional.of(valor) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static String grupo(Matcher m, String nombre) {
        try {
            return m.group(nombre);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** "juan perez" → "Juan Perez"; quita palabras sobrantes del inicio ("yape", "plin"). */
    private static String nombre(String crudo) {
        String sinPrefijo = crudo.strip().replaceFirst("^(yape|plin)[.!:]?\\s+", "").strip();
        if (sinPrefijo.length() < 2) {
            return null;
        }
        var sb = new StringBuilder();
        for (String palabra : sinPrefijo.split("\\s+")) {
            if (!palabra.isEmpty()) {
                sb.append(Character.toUpperCase(palabra.charAt(0))).append(palabra.substring(1)).append(' ');
            }
        }
        return sb.toString().strip();
    }

    /** Minúsculas, sin tildes ni signos de exclamación/interrogación al inicio. */
    static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[¡¿]", "").replaceAll("\\s+", " ").strip();
    }
}
