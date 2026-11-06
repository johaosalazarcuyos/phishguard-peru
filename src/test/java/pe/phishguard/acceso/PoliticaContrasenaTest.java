package pe.phishguard.acceso;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** HU-15: requisitos de la contraseña del panel. */
class PoliticaContrasenaTest {

    @Test
    void aceptaUnaContrasenaLargaConLetrasYNumeros() {
        assertThat(PoliticaContrasena.incumplidos("Bodega-Rosa-2026", "rosa.admin")).isEmpty();
    }

    @Test
    void rechazaContrasenasCortasSinNumerosOConElUsuario() {
        assertThat(PoliticaContrasena.incumplidos("corta1", "admin")).containsExactly("Debe tener al menos 12 caracteres.");
        assertThat(PoliticaContrasena.incumplidos("solamenteletras", "admin")).containsExactly("Debe combinar letras y números.");
        assertThat(PoliticaContrasena.incumplidos("admin-del-panel-1", "admin"))
                .containsExactly("No debe contener el nombre de usuario.");
        assertThat(PoliticaContrasena.incumplidos("Password1234", "rosa")).containsExactly("Es una contraseña demasiado común.");
        assertThat(PoliticaContrasena.incumplidos(null, "rosa")).isNotEmpty();
    }
}
