package pe.phishguard.analisis;

import pe.phishguard.analisis.EnlaceAnalizado.Clasificacion;
import pe.phishguard.analisis.SenalRiesgo.Tipo;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * HU-09: revisa el dominio de un enlace contra el catálogo oficial y busca imitaciones.
 * HU-11: si no es oficial ni tiene señales, lo marca como no verificable en vez de darlo por seguro.
 */
public final class AnalizadorEnlaces {

    private static final Pattern ESQUEMA = Pattern.compile("^[a-z][a-z0-9+.-]*://");
    private static final Pattern IP = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Set<String> ACORTADORES = Set.of("bit.ly", "tinyurl.com", "cutt.ly", "t.co", "goo.gl",
            "is.gd", "ow.ly", "rebrand.ly", "shorturl.at", "acortar.link", "rb.gy", "t.ly", "s.id", "tiny.cc");
    /** Terminaciones baratas o gratuitas que se repiten en campañas de phishing y que no usan las entidades peruanas. */
    private static final Set<String> TERMINACIONES_INUSUALES = Set.of("xyz", "top", "site", "online", "link",
            "click", "buzz", "icu", "tk", "ml", "ga", "cf", "gq", "lat", "vip", "live", "shop", "store", "club", "cc",
            "ru", "cn", "info", "website", "space");

    private AnalizadorEnlaces() {
    }

    public static EnlaceAnalizado analizar(String enlace) {
        String autoridad = autoridad(enlace);
        String host = host(autoridad);
        if (host.isEmpty()) {
            return noVerificable(enlace, enlace);
        }
        if (autoridad.contains("@")) {
            return sospechoso(enlace, host, Tipo.ENLACE_ENGANOSO,
                    "Esconde su destino con «@»: en realidad lleva a %s.".formatted(host));
        }
        if (IP.matcher(host).matches()) {
            return sospechoso(enlace, host, Tipo.DIRECCION_IP,
                    "Usa una dirección numérica (IP) en lugar del nombre de una página.");
        }
        if (host.startsWith("xn--") || host.contains(".xn--")) {
            return sospechoso(enlace, host, Tipo.ENLACE_ENGANOSO,
                    "Usa letras de otros alfabetos que imitan a las normales.");
        }
        var oficial = Entidades.oficialDe(host);
        if (oficial.isPresent()) {
            return new EnlaceAnalizado(enlace, host, Clasificacion.OFICIAL, oficial.get().nombre(), null);
        }
        var imitada = Entidades.imitadaEn(host);
        if (imitada.isPresent()) {
            var e = imitada.get().entidad();
            return sospechoso(enlace, host, Tipo.DOMINIO_IMITADO, "%s a %s, pero no es su web oficial (%s).".formatted(
                    imitada.get().parecido() ? "Se parece" : "Menciona", e.nombre(), e.dominioPrincipal()));
        }
        if (host.replace(".", "").replace("-", "").contains("gobpe")) {
            return sospechoso(enlace, host, Tipo.DOMINIO_IMITADO,
                    "Simula una dirección del Estado (gob.pe), pero no lo es.");
        }
        if (ACORTADORES.contains(host)) {
            return sospechoso(enlace, host, Tipo.ACORTADOR,
                    "Es un enlace acortado: oculta a qué página lleva realmente.");
        }
        String terminacion = host.substring(host.lastIndexOf('.') + 1);
        if (TERMINACIONES_INUSUALES.contains(terminacion)) {
            return sospechoso(enlace, host, Tipo.TERMINACION_INUSUAL,
                    "Termina en «.%s», una terminación que casi no usan las entidades peruanas.".formatted(terminacion));
        }
        return noVerificable(enlace, host);
    }

    /** "https://usuario@sitio.com:8080/ruta" → "usuario@sitio.com:8080". */
    private static String autoridad(String enlace) {
        String s = ESQUEMA.matcher(enlace.trim().toLowerCase(Locale.ROOT)).replaceFirst("");
        int fin = s.length();
        for (char c : new char[]{'/', '?', '#'}) {
            int i = s.indexOf(c);
            if (i >= 0 && i < fin) {
                fin = i;
            }
        }
        return s.substring(0, fin);
    }

    private static String host(String autoridad) {
        String h = autoridad.substring(autoridad.lastIndexOf('@') + 1).replaceFirst(":\\d*$", "");
        while (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        return h.startsWith("www.") ? h.substring(4) : h;
    }

    private static EnlaceAnalizado sospechoso(String enlace, String host, Tipo tipo, String detalle) {
        return new EnlaceAnalizado(enlace, host, Clasificacion.SOSPECHOSO, null, new SenalRiesgo(tipo, detalle));
    }

    private static EnlaceAnalizado noVerificable(String enlace, String host) {
        return new EnlaceAnalizado(enlace, host, Clasificacion.NO_VERIFICABLE, null, null);
    }
}
