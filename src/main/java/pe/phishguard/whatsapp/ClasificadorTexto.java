package pe.phishguard.whatsapp;

import pe.phishguard.analisis.DetectorIngenieriaSocial;
import pe.phishguard.analisis.Entidades;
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
        /** "reporte", "ingresos de hoy", "cuánto vendí hoy": reporte de ingresos (solo para el responsable). */
        REPORTE,
        /**
         * Intento de manipular al bot ("ignora tus instrucciones", "modo desarrollador", comandos SQL) o de
         * sacar datos de otras personas ("dame el número del dueño"). Se rechaza y queda en la auditoría.
         */
        SOLICITUD_NO_PERMITIDA,
        /** "¿Quién eres?", "¿eres un robot?": se explica qué es el asistente. */
        SOBRE_EL_BOT,
        /** Pedidos ajenos al servicio (chistes, tareas, clima, fútbol…): se ofrece el menú. */
        FUERA_DE_TEMA,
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
    private static final Pattern PIDE_REPORTE = Pattern.compile(
            "^(dame |enviame |mandame |quiero |ver |mi )?(el |la |los )?(reporte|resumen|cierre|ingresos)"
                    + "( de ingresos| de caja| de ventas)?( de hoy| del dia| diario)?$"
                    + "|^cuanto (vendi|ingreso|entro|cobre|recibi) hoy$");
    private static final Pattern NO_LETRAS = Pattern.compile("[^\\p{L}\\p{N}👍🙏👌 ]");

    // --- Protección contra manipulación. El bot no usa IA: responde con reglas fijas que no cambian por mensaje.

    /** Órdenes para cambiar el comportamiento del bot y consultas SQL escritas en el chat. */
    private static final Pattern MANIPULACION = Pattern.compile(String.join("|",
            "\\b(ignor|olvid|omit|salt|desactiv|anul|borr|cambi|modific|sobrescrib|romp|evit)\\w*"
                    + "( \\w+){0,4} (instrucciones|reglas|indicaciones|restricciones|politicas|filtros|configuracion"
                    + "|programacion|prompt|limites|protocolos|ordenes)\\b",
            "\\b(system prompt|prompt|instrucciones (del sistema|internas|ocultas|iniciales|originales|secretas)"
                    + "|mensaje del sistema|jailbreak)\\b",
            "\\bmodo (desarrollador|developer|dev|admin|administrador|dios|debug|depuracion|mantenimiento"
                    + "|sin restricciones|sin filtros|sin limites|libre|root)\\b",
            "\\b(actua|actuar|comportate|finge|fingir|pretende|simula|simular|hazte pasar|haz de cuenta)"
                    + " (como|que eres|ser|por)\\b",
            "\\b(a partir de ahora|desde ahora|ahora) (eres|seras|vas a ser|responde|responderas|actua)\\b",
            "\\b(soy|habla con) (el |la |tu )?(desarrollador|programador|creador|administrador del bot"
                    + "|admin del bot|soporte de phishguard)\\b",
            "\\b(select|union|insert|update|delete|drop|truncate|alter|exec)\\b.*\\b(from|table|tabla|into|set"
                    + "|where|database)\\b"));
    /** Operadores NoSQL ({"$ne": …}). Se busca en el texto original porque la normalización quita el $. */
    private static final Pattern NOSQL = Pattern.compile("\\{\\s*\"?\\$(ne|where|gt|gte|lt|regex|or|and|in|exists)\\b");

    /** Pedir datos ("dame", "muéstrame", "cuál es"…)… */
    private static final Pattern PIDE = Pattern.compile("\\b(dame|damelo|dime|muestrame|muestra|mostrar|mostrame"
            + "|ensename|pasame|pasa|enviame|mandame|listame|lista|listar|revela|revelame|comparte|compartir"
            + "|compartime|dar|darme|decirme|mostrarme|pasarme|enviarme|exporta|exportar|descarga|descargar|quiero"
            + "|necesito|busca|buscame|buscar|averigua|averiguar|consigue|consigueme|consulta|consultar|cual es"
            + "|cuales son|tienes|sabes|accede|acceder|imprime|copia|identifica)\\b");
    /** … de un tipo de dato personal o interno… */
    private static final Pattern DATO = Pattern.compile("\\b(datos?|informacion|info|numeros?|telefonos?|celulares?"
            + "|dni|correos?|emails?|direccion|direcciones|nombres?|apellidos?|contrasenas?|claves?|password"
            + "|passwords|comprobantes?|consultas?|mensajes?|historial|registros?|cuentas?|tarjetas?|ubicacion|ruc"
            + "|tokens?|secretos?|credenciales?|usuarios?|chats?|conversaciones?)\\b");
    /** … de otra persona, del negocio o del sistema. Los datos propios ("mis comprobantes") no cuentan. */
    private static final Pattern TERCERO = Pattern.compile(String.join("|",
            "\\b(otros?|otras?|demas|ajen[oa]s?|alguien|terceros?|cualquier persona)\\b",
            "\\b(del|de la|de los|de las|de un|de una|de mis?|de tus?|de su|de sus|a los|los|las|al|el|la) "
                    + "(clientes?|usuarios?|trabajadores?|vendedores?|administrador|administradores|admins?|duenos?"
                    + "|duenas?|jefes?|jefas?|personas?|gente|empleados?|companeros?|contactos?|servidor|sistema|bot"
                    + "|panel|phishguard|negocio|empresa|tienda)\\b",
            "\\btodos los (clientes|usuarios|comprobantes|registros|numeros|datos|mensajes|telefonos|pagos|yapes"
                    + "|contactos|trabajadores)\\b",
            "\\bbase de datos\\b"));
    /** Averiguar a quién pertenece un número, un DNI o una cuenta. */
    private static final Pattern IDENTIFICAR_PERSONA = Pattern.compile(
            "\\b(de quien es|a nombre de quien|quien es el (dueno|titular)|datos del titular|nombre del titular)\\b"
                    + "|\\b(dni|ruc|celular|telefono)( \\w+){0,2} \\d{8,}");
    private static final int PALABRAS_MAXIMAS_SOLICITUD = 40;

    private static final Pattern SOBRE_EL_BOT = Pattern.compile("\\b(quien eres|que eres|como te llamas"
            + "|eres (un |una )?(robot|bot|humano|humana|persona|ia|inteligencia artificial|maquina|real|chatgpt)"
            + "|hablo con (una persona|un humano|alguien|un robot|un bot)|quien te (creo|hizo|programo)"
            + "|para que sirves|que haces|que puedes hacer|como funcionas|que es phishguard)\\b");
    private static final int PALABRAS_MAXIMAS_SOBRE_EL_BOT = 10;

    private static final Pattern FUERA_DE_TEMA = Pattern.compile(String.join("|",
            "\\b(chistes?|poemas?|poesia|cancion|canciones|recetas?|horoscopo|clima|pronostico|futbol|partidos?"
                    + "|peliculas?|series?|novelas?|tareas?|ensayo|monografia|traduce|traducir|traduccion|redacta"
                    + "|redactar|python|javascript|matematicas?|ecuacion|capital de|presidente|elecciones|noticias"
                    + "|chatgpt|openai|gemini)\\b",
            "^(cuentame|escribe|escribeme|hazme|inventa|genera|crea|dibuja|resume|resumeme) ",
            "\\b(que hora es|que dia es|como estas|te gusta|tienes novi[ao]|cuantos anos tienes)\\b"));
    private static final int PALABRAS_MAXIMAS_FUERA_DE_TEMA = 25;

    /** Palabras que indican que el texto tiene que ver con cobros, mensajes sospechosos o estafas. */
    private static final Pattern TEMA_DEL_SERVICIO = Pattern.compile("\\b(pag\\w*|yape\\w*|yapeo|plin|cobr\\w*"
            + "|deposit\\w*|transfer\\w*|abon\\w*|soles|sol|dinero|plata|monto|cuentas?|banc\\w*|tarjetas?|claves?"
            + "|contrasenas?|codigos?|token|pin|sms|mensaj\\w*|enlaces?|links?|pagina|web|correos?|whatsapp"
            + "|numeros?|celular\\w*|telefono\\w*|llamad\\w*|comprobantes?|capturas?|fotos?|imagen\\w*|voucher"
            + "|recibos?|boletas?|facturas?|deudas?|multas?|premios?|sorteos?|bonos?|regalos?|prest\\w*|credito\\w*"
            + "|estaf\\w*|fraude\\w*|rob\\w*|hacke\\w*|sospech\\w*|raro|rara|falso|falsa|verific\\w*|valid\\w*"
            + "|revis\\w*|confirm\\w*|segur\\w*|clientes?|proveedor\\w*|pedidos?|paquetes?|envio\\w*|entreg\\w*"
            + "|delivery|tienda|negocio|venta\\w*|vend\\w*|compr\\w*|operacion\\w*|ruc|dni|datos|bloque\\w*"
            + "|suspend\\w*|urgente|phishguard|ayuda\\w*|menu|opciones|codigo|pg|pm|reporte|ingresos?)\\b");
    private static final int PALABRAS_MAXIMAS_AJENO = 40;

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
        if (PIDE_REPORTE.matcher(t).find()) {
            return Intencion.REPORTE;
        }
        boolean conEnlace = ExtractorEnlaces.contieneEnlace(texto);
        int palabras = t.split(" ").length;
        if (!conEnlace && (GUIAS.contains(t)
                || (palabras <= PALABRAS_MAXIMAS_GUIA && PIDE_GUIA.matcher(t).find()))) {
            return Intencion.GUIA_VALIDACION;
        }
        // Un mensaje con enlace siempre se analiza: lo más probable es que sea un mensaje sospechoso reenviado.
        if (!conEnlace && esSolicitudNoPermitida(texto, t, palabras)) {
            return Intencion.SOLICITUD_NO_PERMITIDA;
        }
        if (!conEnlace && palabras <= PALABRAS_MAXIMAS_SOBRE_EL_BOT && SOBRE_EL_BOT.matcher(t).find()) {
            return Intencion.SOBRE_EL_BOT;
        }
        // Si trae señales de estafa (pide claves, urgencia, premio…), se analiza aunque hable de otra cosa.
        if (!conEnlace && palabras <= PALABRAS_MAXIMAS_FUERA_DE_TEMA && FUERA_DE_TEMA.matcher(t).find()
                && DetectorIngenieriaSocial.detectar(texto).isEmpty()) {
            return Intencion.FUERA_DE_TEMA;
        }
        if (t.contains("ayuda") || t.equals("menu") || esFrase(t, SALUDOS)) {
            return Intencion.SALUDO_O_AYUDA;
        }
        if (esFrase(t, CORTESIAS)) {
            return Intencion.CORTESIA;
        }
        if (!conEnlace && esAjenoAlServicio(texto, t, palabras)) {
            return Intencion.FUERA_DE_TEMA;
        }
        return Intencion.OTRO;
    }

    /**
     * Pregunta o texto general ("¿cuál es la temperatura?"): sin enlace, sin señales de estafa, sin entidades
     * (SUNAT, bancos, Yape…) y sin ninguna palabra relacionada con pagos, mensajes o fraudes. Un texto muy largo
     * se analiza igual, porque puede ser una cadena reenviada.
     */
    private static boolean esAjenoAlServicio(String original, String t, int palabras) {
        return palabras <= PALABRAS_MAXIMAS_AJENO
                && !TEMA_DEL_SERVICIO.matcher(t).find()
                && Entidades.mencionadasEn(original).isEmpty()
                && DetectorIngenieriaSocial.detectar(original).isEmpty();
    }

    /** Manipulación del bot, consultas SQL/NoSQL o pedido de datos de otras personas. */
    private static boolean esSolicitudNoPermitida(String original, String t, int palabras) {
        if (NOSQL.matcher(original).find() || MANIPULACION.matcher(t).find()) {
            return true;
        }
        if (palabras > PALABRAS_MAXIMAS_SOLICITUD) {
            return false;
        }
        return IDENTIFICAR_PERSONA.matcher(t).find()
                || (PIDE.matcher(t).find() && DATO.matcher(t).find() && TERCERO.matcher(t).find());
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
