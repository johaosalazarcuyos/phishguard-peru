package pe.phishguard.lectura;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrae los datos visibles de un comprobante Yape/Plin a partir del texto que devuelve el OCR.
 * <p>
 * El OCR no siempre respeta el orden visual (puede leer primero todas las etiquetas y luego los valores),
 * por eso cada dato se busca primero junto a su etiqueta y, si no aparece, con una regla de respaldo.
 */
@Component
public class ComprobanteParser {

    private static final Map<String, Integer> MESES = Map.ofEntries(
            Map.entry("ene", 1), Map.entry("feb", 2), Map.entry("mar", 3), Map.entry("abr", 4),
            Map.entry("may", 5), Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("ago", 8),
            Map.entry("set", 9), Map.entry("sep", 9), Map.entry("oct", 10), Map.entry("nov", 11),
            Map.entry("dic", 12));

    private static final Pattern MONTO = Pattern.compile(
            "S/\\.?\\s*(\\d{1,3}(?:[.,]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)(?!\\d)");
    private static final Pattern FECHA_TEXTO = Pattern.compile(
            "(\\d{1,2})\\s*(?:de\\s+)?(ene|feb|mar|abr|may|jun|jul|ago|set|sep|oct|nov|dic)[a-z]*\\.?\\s*(?:de\\s+)?(\\d{4})");
    private static final Pattern FECHA_NUMERICA = Pattern.compile("(\\d{1,2})/(\\d{1,2})/(\\d{4})");
    private static final Pattern HORA = Pattern.compile("(\\d{1,2}):(\\d{2})\\s*(?:([ap])\\.?\\s*m\\.?)?");
    private static final Pattern CODIGO_SEGURIDAD = Pattern.compile("codigo de seguridad\\s*(\\d)\\s*(\\d)\\s*(\\d)(?!\\d)");
    /** Algunos bancos usan números de operación alfanuméricos (p. ej. "83B9AC7D71F2"). */
    private static final Pattern OPERACION = Pattern.compile(
            "(?:nro\\.?|n\\.?\\s*[°º]|numero|n[uú]m\\.?)\\s*de\\s*operacion\\s*:?\\s*([a-z0-9]{5,20})(?![a-z0-9])");
    private static final Pattern ETIQUETA_DESTINATARIO = Pattern.compile(
            "^(contacto|destinatario|beneficiario|enviado a)\\b.*");
    /** Valor suelto de n.° de operación: 6 a 12 dígitos, o alfanumérico en mayúsculas con al menos 4 dígitos. */
    private static final Pattern SOLO_DIGITOS = Pattern.compile("^(?:\\d{6,12}|(?=(?:[A-Z]*\\d){4})[A-Z0-9]{6,20})$");
    private static final Pattern DIGITOS_ESPACIADOS = Pattern.compile("^(\\d)\\s+(\\d)\\s+(\\d)$");
    private static final Pattern CELULAR = Pattern.compile("\\*{3}\\s*\\*{3}\\s*(\\d{3})");
    private static final List<String> PALABRAS_CLAVE = List.of(
            "yape", "plin", "codigo", "seguridad", "datos", "transaccion", "operacion", "celular", "destino",
            "fecha", "hora", "monto", "pago", "exitos", "enviado", "envio", "importe", "comision", "entidad",
            "cuenta", "origen", "contacto", "tipo de", "caso de prueba");
    /**
     * El "S/" en superíndice de Yape el OCR lo suele leer como "SI", "S1", "S|", "$", "$/" o "$$". Solo se acepta si
     * la línea contiene únicamente eso y el monto, para no confundir frases como "si 35 personas".
     */
    private static final Pattern MONTO_OCR = Pattern.compile(
            "(?m)^\\s*[S$]{1,2}\\s*[/I1l|\\\\]?\\.?\\s*(\\d{1,3}(?:[.,]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)\\s*$");

    public DatosComprobante parse(String textoOcr) {
        if (textoOcr == null || textoOcr.isBlank()) {
            return new DatosComprobante(null, null, null, null, null, null, null, null);
        }
        String original = textoOcr.replace("\r", "");
        String normal = normalizar(original);
        List<String> lineas = Arrays.stream(original.split("\n")).map(String::trim).filter(l -> !l.isEmpty()).toList();

        BigDecimal monto = monto(original);
        return new DatosComprobante(
                billetera(normal),
                monto,
                fecha(normal),
                hora(normal, posicionFecha(normal)),
                destinatario(lineas),
                codigoSeguridad(normal, lineas),
                numeroOperacion(normal, lineas),
                celular(original));
    }

    private static Billetera billetera(String t) {
        if (t.contains("yapeaste") || t.contains("te yapearon") || t.contains("yapeo")) {
            return Billetera.YAPE;
        }
        boolean yape = t.contains("yape");
        boolean plin = t.contains("plin");
        if (plin && !yape) {
            return Billetera.PLIN;
        }
        return yape ? Billetera.YAPE : null;
    }

    private static BigDecimal monto(String t) {
        Matcher m = MONTO.matcher(t);
        if (m.find()) {
            return normalizarMonto(m.group(1));
        }
        m = MONTO_OCR.matcher(t);
        return m.find() ? normalizarMonto(m.group(1)) : null;
    }

    private static boolean esLineaDeMonto(String linea) {
        return MONTO.matcher(linea).find() || MONTO_OCR.matcher(linea).find();
    }

    /** En Perú se usa coma de miles y punto decimal ("1,500.50"); se toleran variantes del OCR. */
    static BigDecimal normalizarMonto(String valor) {
        int ultimoPunto = valor.lastIndexOf('.');
        int ultimaComa = valor.lastIndexOf(',');
        String limpio;
        if (ultimoPunto >= 0 && ultimaComa >= 0) {
            char decimal = ultimoPunto > ultimaComa ? '.' : ',';
            char miles = decimal == '.' ? ',' : '.';
            limpio = valor.replace(String.valueOf(miles), "").replace(decimal, '.');
        } else if (ultimoPunto >= 0 || ultimaComa >= 0) {
            int pos = Math.max(ultimoPunto, ultimaComa);
            char sep = valor.charAt(pos);
            boolean esMiles = valor.length() - pos - 1 == 3;
            limpio = esMiles ? valor.replace(String.valueOf(sep), "") : valor.replace(sep, '.');
        } else {
            limpio = valor;
        }
        try {
            return new BigDecimal(limpio);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDate fecha(String t) {
        try {
            Matcher m = FECHA_TEXTO.matcher(t);
            if (m.find()) {
                return LocalDate.of(Integer.parseInt(m.group(3)), MESES.get(m.group(2)), Integer.parseInt(m.group(1)));
            }
            m = FECHA_NUMERICA.matcher(t);
            if (m.find()) {
                return LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            }
        } catch (DateTimeException e) {
            return null;
        }
        return null;
    }

    /** Dónde empieza la fecha en el texto, o -1. Sirve para no confundir la hora del comprobante con la del celular. */
    private static int posicionFecha(String t) {
        Matcher m = FECHA_TEXTO.matcher(t);
        if (m.find()) {
            return m.start();
        }
        m = FECHA_NUMERICA.matcher(t);
        return m.find() ? m.start() : -1;
    }

    /**
     * Las capturas suelen incluir la hora del celular en la barra superior ("6:47"); por eso se busca primero
     * la hora que aparece después de la fecha del comprobante.
     */
    private static LocalTime hora(String t, int desde) {
        if (desde >= 0) {
            LocalTime cercana = primeraHora(t.substring(desde));
            if (cercana != null) {
                return cercana;
            }
        }
        return primeraHora(t);
    }

    private static LocalTime primeraHora(String t) {
        Matcher m = HORA.matcher(t);
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int min = Integer.parseInt(m.group(2));
            String ampm = m.group(3);
            if (ampm != null) {
                if (h < 1 || h > 12) continue;
                h = h % 12 + ("p".equals(ampm) ? 12 : 0);
            }
            if (h <= 23 && min <= 59) {
                return LocalTime.of(h, min);
            }
        }
        return null;
    }

    private static String codigoSeguridad(String t, List<String> lineas) {
        Matcher m = CODIGO_SEGURIDAD.matcher(t);
        if (m.find()) {
            return m.group(1) + m.group(2) + m.group(3);
        }
        if (!t.contains("codigo de seguridad")) {
            return null;
        }
        // Respaldo: el OCR separó etiqueta y valor. Yape muestra el código en tres recuadros, que el OCR lee como
        // "3 1 8" en una línea o como tres líneas de un dígito.
        for (int i = 0; i < lineas.size(); i++) {
            Matcher espaciado = DIGITOS_ESPACIADOS.matcher(lineas.get(i));
            if (espaciado.matches()) {
                return espaciado.group(1) + espaciado.group(2) + espaciado.group(3);
            }
            if (i + 2 < lineas.size() && esDigito(lineas.get(i)) && esDigito(lineas.get(i + 1)) && esDigito(lineas.get(i + 2))) {
                return lineas.get(i) + lineas.get(i + 1) + lineas.get(i + 2);
            }
        }
        return null;
    }

    private static boolean esDigito(String linea) {
        return linea.length() == 1 && Character.isDigit(linea.charAt(0));
    }

    private static String numeroOperacion(String t, List<String> lineas) {
        Matcher m = OPERACION.matcher(t);
        while (m.find()) {
            // Debe tener al menos un dígito: si no, es la siguiente etiqueta ("destino"), no el número.
            if (m.group(1).chars().anyMatch(Character::isDigit)) {
                return m.group(1).toUpperCase(Locale.ROOT);
            }
        }
        // Respaldo: el OCR separó etiqueta y valor; se toma la última línea que parece un n.° de operación.
        if (t.contains("operacion")) {
            for (int i = lineas.size() - 1; i >= 0; i--) {
                String l = lineas.get(i).replace(" ", "");
                if (SOLO_DIGITOS.matcher(l).matches()) {
                    return l;
                }
            }
        }
        return null;
    }

    private static String celular(String t) {
        Matcher m = CELULAR.matcher(t);
        return m.find() ? m.group(1) : null;
    }

    /** El nombre suele ser la primera línea con letras después del monto (Yape lo enmascara con "*"). */
    private static String destinatario(List<String> lineas) {
        String porEtiqueta = destinatarioPorEtiqueta(lineas);
        if (porEtiqueta != null) {
            return porEtiqueta;
        }
        int inicio = -1;
        for (int i = 0; i < lineas.size(); i++) {
            if (esLineaDeMonto(lineas.get(i)) || lineas.get(i).matches("^[\\d.,]+$") && i > 0
                    && lineas.get(i - 1).trim().equals("S/")) {
                inicio = i + 1;
                break;
            }
        }
        if (inicio < 0) {
            return null;
        }
        for (int i = inicio; i < Math.min(lineas.size(), inicio + 3); i++) {
            String l = lineas.get(i);
            String n = normalizar(l);
            boolean tieneLetras = l.chars().filter(Character::isLetter).count() >= 3;
            boolean esClave = PALABRAS_CLAVE.stream().anyMatch(n::contains);
            if (tieneLetras && !esClave && !FECHA_TEXTO.matcher(n).find()) {
                return l.length() > 120 ? l.substring(0, 120) : l;
            }
        }
        return null;
    }

    /** Bancos y Plin: "Contacto Jorge Salinas" o la etiqueta en una línea y el nombre en la siguiente. */
    private static String destinatarioPorEtiqueta(List<String> lineas) {
        for (int i = 0; i < lineas.size(); i++) {
            Matcher m = ETIQUETA_DESTINATARIO.matcher(normalizar(lineas.get(i)));
            if (!m.matches()) {
                continue;
            }
            String enLinea = lineas.get(i).substring(m.end(1)).replaceFirst("^[\\s:]+", "");
            String candidato = !enLinea.isBlank() ? enLinea : (i + 1 < lineas.size() ? lineas.get(i + 1) : "");
            String n = normalizar(candidato);
            boolean tieneLetras = candidato.chars().filter(Character::isLetter).count() >= 3;
            if (tieneLetras && PALABRAS_CLAVE.stream().noneMatch(n::contains) && !n.startsWith("tipo")) {
                return candidato.length() > 120 ? candidato.substring(0, 120) : candidato;
            }
        }
        return null;
    }

    /** Minúsculas y sin tildes, para comparar etiquetas sin depender de cómo las leyó el OCR. */
    private static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
