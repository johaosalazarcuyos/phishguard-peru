package pe.phishguard.whatsapp;

/**
 * Usuario de WhatsApp al que se responde. Puede venir con teléfono, con identificador por negocio (BSUID) o ambos.
 */
public record Destinatario(String telefono, String userId) {

    /** Identifica al usuario entre mensajes: el BSUID es estable; el teléfono puede no venir. */
    public String clave() {
        return tieneTexto(userId) ? userId : telefono;
    }

    public boolean esValido() {
        return tieneTexto(telefono) || tieneTexto(userId);
    }

    /** Versión enmascarada para logs: no se guardan identificadores completos (Ley 29733). */
    public String enmascarado() {
        String valor = tieneTexto(telefono) ? telefono : userId;
        if (!tieneTexto(valor) || valor.length() < 4) {
            return "***";
        }
        return "***" + valor.substring(valor.length() - 3);
    }

    static boolean tieneTexto(String s) {
        return s != null && !s.isBlank();
    }
}
