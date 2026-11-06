package pe.phishguard.analisis;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Catálogo de entidades que los estafadores suelen suplantar en el Perú y sus dominios oficiales (HU-09).
 * Desde E07 el catálogo vigente es la lista blanca de la base de datos (tabla dominio_oficial), que el
 * administrador gestiona en el panel; {@link #PREDETERMINADO} es el catálogo inicial y el de las pruebas.
 */
public final class Entidades {

    /**
     * @param dominios     dominios oficiales; también valen sus subdominios ("renta.sunat.gob.pe")
     * @param palabrasClave cómo aparece el nombre en un dominio o en un mensaje, sin tildes ni espacios
     */
    public record Entidad(String nombre, List<String> dominios, List<String> palabrasClave) {

        public String dominioPrincipal() {
            return dominios.getFirst();
        }

        boolean esDominioPropio(String host) {
            return dominios.stream().anyMatch(d -> Entidades.perteneceA(host, d));
        }
    }

    public static final List<Entidad> PREDETERMINADO = List.of(
            new Entidad("SUNAT", List.of("sunat.gob.pe", "gob.pe"), List.of("sunat")),
            new Entidad("RENIEC", List.of("reniec.gob.pe", "gob.pe"), List.of("reniec")),
            new Entidad("BCP", List.of("viabcp.com"), List.of("viabcp", "bcp")),
            new Entidad("Interbank", List.of("interbank.pe"), List.of("interbank")),
            new Entidad("BBVA", List.of("bbva.pe"), List.of("bbva")),
            new Entidad("Scotiabank", List.of("scotiabank.com.pe"), List.of("scotiabank")),
            new Entidad("Banco de la Nación", List.of("bn.com.pe"), List.of("bancodelanacion", "banconacion")),
            new Entidad("Yape", List.of("yape.com.pe"), List.of("yape")),
            new Entidad("Plin", List.of("plin.pe"), List.of("plin")),
            new Entidad("Serpost", List.of("serpost.com.pe"), List.of("serpost")));

    /** Cualquier dirección del Estado peruano termina en gob.pe. */
    public static final Entidad ESTADO = new Entidad("el Estado peruano", List.of("gob.pe"), List.of());

    /** Catálogo en uso. Se reemplaza completo (nunca se modifica en el lugar), así que se puede leer sin bloqueos. */
    private static volatile List<Entidad> catalogo = PREDETERMINADO;

    private static final Pattern TILDES = Pattern.compile("\\p{M}+");
    private static final Set<String> NO_ES_MARCA = Set.of("www", "com", "pe", "net", "org");

    private Entidades() {
    }

    public static List<Entidad> catalogo() {
        return catalogo;
    }

    /** E07: aplica la lista blanca vigente. Lo llama ListaBlancaService al arrancar y tras cada cambio. */
    public static void usar(List<Entidad> nuevo) {
        catalogo = List.copyOf(nuevo);
    }

    /** Entidad dueña del dominio; la más específica si hay varias ("sunat.gob.pe" antes que "gob.pe"). */
    public static Optional<Entidad> oficialDe(String host) {
        Entidad mejor = null;
        int largo = 0;
        for (Entidad e : catalogo) {
            for (String d : e.dominios()) {
                if (!d.equals("gob.pe") && d.length() > largo && perteneceA(host, d)) {
                    mejor = e;
                    largo = d.length();
                }
            }
        }
        if (mejor != null) {
            return Optional.of(mejor);
        }
        return perteneceA(host, "gob.pe") ? Optional.of(ESTADO) : Optional.empty();
    }

    /**
     * Entidad cuyo nombre aparece en el dominio sin ser suyo: "sunat-pagos.com", "viabcp.com.verificar.xyz",
     * "1nterbank.pe" o "sunnat.com". Solo se llama con dominios que no son oficiales.
     */
    public static Optional<Coincidencia> imitadaEn(String host) {
        String limpio = sinLeet(host);
        String compacto = limpio.replace(".", "").replace("-", "");
        List<String> partes = List.of(limpio.split("[.-]"));
        List<Entidad> actual = catalogo;
        for (Entidad e : actual) {
            for (String clave : e.palabrasClave()) {
                if (contieneMarca(compacto, partes, clave)) {
                    return Optional.of(new Coincidencia(e, false));
                }
            }
        }
        for (Entidad e : actual) {
            for (String clave : e.palabrasClave()) {
                if (clave.length() >= 5 && partes.stream()
                        .anyMatch(p -> !NO_ES_MARCA.contains(p) && p.length() >= 4 && distancia(p, clave) == 1)) {
                    return Optional.of(new Coincidencia(e, true));
                }
            }
        }
        return Optional.empty();
    }

    /** @param parecido true si no aparece el nombre exacto sino uno con una letra cambiada ("sunnat") */
    public record Coincidencia(Entidad entidad, boolean parecido) { }

    /** Entidades que el texto de un mensaje dice representar ("SUNAT le informa…", "Banco de la Nación"). */
    public static List<Entidad> mencionadasEn(String texto) {
        String t = " " + normalizar(texto).replaceAll("[^a-z0-9]+", " ") + " ";
        String compacto = t.replace(" ", "");
        return catalogo.stream()
                .filter(e -> e.palabrasClave().stream().anyMatch(clave -> clave.length() >= 7
                        ? compacto.contains(clave)
                        : t.contains(" " + clave + " ")))
                .toList();
    }

    static boolean perteneceA(String host, String dominio) {
        return host.equals(dominio) || host.endsWith("." + dominio);
    }

    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return TILDES.matcher(Normalizer.normalize(texto, Normalizer.Form.NFD)).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /** Los nombres largos se buscan en todo el dominio; los cortos ("bcp", "yape") solo al inicio o fin de una parte. */
    private static boolean contieneMarca(String compacto, List<String> partes, String clave) {
        if (clave.length() >= 5) {
            return compacto.contains(clave);
        }
        return partes.stream().anyMatch(p -> p.startsWith(clave) || p.endsWith(clave));
    }

    /** "1nterbank" → "interbank", "yap3" → "yape": números usados en lugar de letras. */
    private static String sinLeet(String host) {
        return host.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a')
                .replace('5', 's').replace('7', 't');
    }

    /** Distancia de edición con transposiciones: "sunnat", "suant" e "interbnak" están a 1 de su marca. */
    static int distancia(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + costo);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
