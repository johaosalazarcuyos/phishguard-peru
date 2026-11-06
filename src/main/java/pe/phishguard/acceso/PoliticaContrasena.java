package pe.phishguard.acceso;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** HU-15: requisitos mínimos de una contraseña del panel. */
public final class PoliticaContrasena {

    public static final int LONGITUD_MINIMA = 12;
    /** BCrypt solo considera los primeros 72 bytes. */
    public static final int LONGITUD_MAXIMA = 72;
    private static final Set<String> COMUNES = Set.of("123456789012", "contrasena123", "contraseña123",
            "password1234", "phishguard123", "administrador1", "qwertyuiop12");

    private PoliticaContrasena() {
    }

    /** @return los requisitos que no cumple; vacío si es válida */
    public static List<String> incumplidos(String password, String usuario) {
        var errores = new ArrayList<String>();
        if (password == null || password.length() < LONGITUD_MINIMA) {
            errores.add("Debe tener al menos %d caracteres.".formatted(LONGITUD_MINIMA));
            return errores;
        }
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > LONGITUD_MAXIMA) {
            errores.add("Debe tener como máximo %d caracteres.".formatted(LONGITUD_MAXIMA));
        }
        if (!password.chars().anyMatch(Character::isLetter) || !password.chars().anyMatch(Character::isDigit)) {
            errores.add("Debe combinar letras y números.");
        }
        String minuscula = password.toLowerCase(Locale.ROOT);
        if (usuario != null && !usuario.isBlank() && minuscula.contains(usuario.toLowerCase(Locale.ROOT))) {
            errores.add("No debe contener el nombre de usuario.");
        }
        if (COMUNES.contains(minuscula)) {
            errores.add("Es una contraseña demasiado común.");
        }
        return errores;
    }
}
