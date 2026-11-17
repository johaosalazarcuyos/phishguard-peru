package pe.phishguard.whatsapp;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Opciones que el usuario puede tocar en los botones y en el menú de lista de WhatsApp.
 * El {@code id} es lo que Meta devuelve al webhook cuando se toca la opción.
 * Límites de Meta: título de fila 24 caracteres, título de botón 20, descripción 72.
 */
public enum Opcion {

    COMPROBANTE("op_comprobante", "📸 Revisar comprobante", "📸 Otro comprobante",
            "Envíame la captura del Yape o Plin que te mostró el cliente"),
    MENSAJE("op_mensaje", "🔗 Mensaje o enlace", "🔗 Revisar otro",
            "SMS, chat o enlace que dice ser de la SUNAT, un banco o Yape"),
    VALIDAR("op_validar", "🔎 Validar un pago", "🔎 Validar un pago",
            "Cómo confirmar en la app que el dinero llegó de verdad"),
    CODIGO("op_codigo", "📋 Consultar un código", "📋 Ver un código",
            "Revisa el estado de un envío con su código PG o PM"),
    PRIVACIDAD("op_privacidad", "🔒 Privacidad", "🔒 Privacidad",
            "Qué datos guardo, quién los ve y qué nunca te pediré"),
    MENU("op_menu", "☰ Menú", "☰ Menú", "Ver todo lo que puedo hacer");

    static final int MAX_BOTONES = 3;
    static final int MAX_FILAS = 10;
    static final int MAX_TITULO_BOTON = 20;
    static final int MAX_TITULO_FILA = 24;
    static final int MAX_DESCRIPCION = 72;

    /** Opciones del menú principal, en el orden en que se muestran. */
    static final List<Opcion> MENU_PRINCIPAL = List.of(COMPROBANTE, MENSAJE, VALIDAR, CODIGO, PRIVACIDAD);

    private final String id;
    private final String titulo;
    private final String tituloCorto;
    private final String descripcion;

    Opcion(String id, String titulo, String tituloCorto, String descripcion) {
        this.id = id;
        this.titulo = titulo;
        this.tituloCorto = tituloCorto;
        this.descripcion = descripcion;
    }

    public String id() {
        return id;
    }

    String tituloBoton() {
        return recortar(tituloCorto, MAX_TITULO_BOTON);
    }

    Map<String, Object> comoFila() {
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("id", id);
        fila.put("title", recortar(titulo, MAX_TITULO_FILA));
        fila.put("description", recortar(descripcion, MAX_DESCRIPCION));
        return fila;
    }

    /** Opción tocada por el usuario; vacío si el id no es nuestro (nunca se confía en él para otra cosa). */
    public static Optional<Opcion> desdeId(String id) {
        return Arrays.stream(values()).filter(o -> o.id.equals(id)).findFirst();
    }

    /** Recorta por caracteres reales (un emoji cuenta como uno), sin partir un emoji a la mitad. */
    static String recortar(String texto, int maximo) {
        if (texto.codePointCount(0, texto.length()) <= maximo) {
            return texto;
        }
        return texto.substring(0, texto.offsetByCodePoints(0, maximo - 1)).stripTrailing() + "…";
    }
}
