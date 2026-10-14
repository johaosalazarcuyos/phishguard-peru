package pe.phishguard.consulta;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Encuentra enlaces en un texto, incluidos los que llegan sin "https://" (habitual en SMS fraudulentos:
 * "sunat-pagos.com/deuda", "bit.ly/3xYz").
 */
public final class ExtractorEnlaces {

    private static final int MAXIMO = 10;
    private static final Pattern CON_ESQUEMA = Pattern.compile("(?i)\\bhttps?://[^\\s<>\"'«»]+");
    private static final Pattern WWW = Pattern.compile("(?i)(?<![\\w@.-])www\\.[^\\s<>\"'«»]+");
    /** Sin esquema solo se aceptan dominios de primer nivel conocidos, para no confundir "ok.gracias" con un enlace. */
    private static final Pattern DOMINIO = Pattern.compile(
            "(?i)(?<![\\w@.-])(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+"
                    + "(?:com|net|org|pe|info|biz|xyz|top|site|online|link|io|co|me|ly|app|shop|store|club|live|"
                    + "us|cc|tk|ml|ga|cf|gq|ru|cn|buzz|icu|vip|click|lat|tech|space|website|page|cloud|digital)"
                    + "(?![\\w-])(?:[/?#][^\\s<>\"'«»]*)?");
    private static final String PUNTUACION_FINAL = ".,;:!?)]}*_~";

    private ExtractorEnlaces() {
    }

    public static List<String> extraer(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        Set<String> enlaces = new LinkedHashSet<>();
        String resto = consumir(CON_ESQUEMA, texto, enlaces);
        resto = consumir(WWW, resto, enlaces);
        consumir(DOMINIO, resto, enlaces);
        return new ArrayList<>(enlaces).subList(0, Math.min(enlaces.size(), MAXIMO));
    }

    /** Agrega las coincidencias y las borra del texto para que el siguiente patrón no las vuelva a contar. */
    private static String consumir(Pattern patron, String texto, Set<String> enlaces) {
        Matcher m = patron.matcher(texto);
        StringBuilder resto = new StringBuilder();
        while (m.find()) {
            String enlace = recortar(m.group());
            if (enlace.contains(".")) {
                enlaces.add(enlace);
            }
            m.appendReplacement(resto, " ");
        }
        m.appendTail(resto);
        return resto.toString();
    }

    private static String recortar(String enlace) {
        String e = enlace;
        while (!e.isEmpty() && PUNTUACION_FINAL.indexOf(e.charAt(e.length() - 1)) >= 0) {
            e = e.substring(0, e.length() - 1);
        }
        return e.length() > 300 ? e.substring(0, 300) : e;
    }

    public static boolean contieneEnlace(String texto) {
        return !extraer(texto).isEmpty();
    }
}
