package pe.phishguard.whatsapp;

import pe.phishguard.lectura.ExtractorEnlaces;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decide qué quiso decir el usuario con un mensaje de texto.
 */
public final class ClasificadorTexto {

    public enum Intencion {
        /** "hola", "ayuda", "menú"…: se responde con la bienvenida y el alcance (HU-01). */
        SALUDO_O_AYUDA,
        /** "gracias", "ok"…: respuesta breve, sin repetir la bienvenida. */
        CORTESIA,
        /** "validar", "¿cómo verifico un yape?"…: guía para confirmar el ingreso en la app (HU-13). */
        GUIA_VALIDACION,
        OTRO
    }

    private static final Set<String> SALUDOS = Set.of(
            "hola", "holi", "hi", "hello", "buenas", "buenos dias", "buen dia", "buenas tardes", "buenas noches",
            "ayuda", "menu", "inicio", "info", "informacion", "opciones", "empezar", "comenzar");
    private static final Set<String> CORTESIAS = Set.of(
            "gracias", "muchas gracias", "ok", "okey", "oka", "listo", "vale", "ya", "perfecto", "entendido",
            "genial", "chevere", "de acuerdo", "👍", "🙏", "👌");
    private static final Set<String> GUIAS = Set.of("validar", "verificar", "comprobar", "guia", "como valido",
            "como verifico", "como compruebo", "como confirmo");
    /** Solo preguntas del propio usuario ("cómo verifico un yape"), no órdenes de un estafador ("verifica tu cuenta Yape"). */
    private static final Pattern PIDE_GUIA = Pattern.compile(
            "^(como|quiero|necesito|puedo|ayudame a|me ayudas a|para) .*\\b(valid|verific|comprob|comprueb|confirm)\\w*\\b"
                    + ".*\\b(pago|pagos|yape|yapeo|plin|abono|ingreso|deposito)\\b");
    private static final int PALABRAS_MAXIMAS_GUIA = 8;
    private static final Pattern NO_LETRAS = Pattern.compile("[^\\p{L}\\p{N}👍🙏👌 ]");

    /** "PG-000066", "pg 66", "estado PM-000004". */
    private static final Pattern CODIGO = Pattern.compile("(?i)\\b(PG|PM)\\s*-?\\s*(\\d{1,9})\\b");
    private static final int PALABRAS_MAXIMAS_CONSULTA_ESTADO = 4;

    /** Código de comprobante (PG) o consulta (PM) por el que se pregunta. */
    public record CodigoConsultado(String prefijo, long id) {
    }

    private ClasificadorTexto() {
    }

    /** HU-04: el usuario pregunta por el estado de un código ("PG-000066", "estado PM-4"). */
    public static Optional<CodigoConsultado> codigoConsultado(String texto) {
        if (texto == null || texto.trim().split("\\s+").length > PALABRAS_MAXIMAS_CONSULTA_ESTADO) {
            return Optional.empty();
        }
        var m = CODIGO.matcher(texto);
        if (!m.find()) {
            return Optional.empty();
        }
        return Optional.of(new CodigoConsultado(m.group(1).toUpperCase(Locale.ROOT), Long.parseLong(m.group(2))));
    }

    public static Intencion clasificar(String texto) {
        if (texto != null && texto.strip().equals("?")) {
            return Intencion.SALUDO_O_AYUDA;
        }
        String t = normalizar(texto);
        if (t.isEmpty()) {
            return Intencion.OTRO;
        }
        if (!ExtractorEnlaces.contieneEnlace(texto) && (GUIAS.contains(t)
                || (t.split(" ").length <= PALABRAS_MAXIMAS_GUIA && PIDE_GUIA.matcher(t).find()))) {
            return Intencion.GUIA_VALIDACION;
        }
        if (t.contains("ayuda") || t.equals("menu") || esFrase(t, SALUDOS)) {
            return Intencion.SALUDO_O_AYUDA;
        }
        if (esFrase(t, CORTESIAS)) {
            return Intencion.CORTESIA;
        }
        return Intencion.OTRO;
    }

    /** Coincide si el mensaje es una de las frases, sola o seguida de una cortesía corta ("hola, buenas"). */
    private static boolean esFrase(String t, Set<String> frases) {
        if (frases.contains(t)) {
            return true;
        }
        if (t.split(" ").length > 4) {
            return false;
        }
        return frases.stream().anyMatch(f -> t.startsWith(f + " "));
    }

    static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return NO_LETRAS.matcher(sinTildes.toLowerCase(Locale.ROOT)).replaceAll(" ").replaceAll("\\s+", " ").trim();
    }
}
