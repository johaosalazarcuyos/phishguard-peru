package pe.phishguard.acceso;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** HU-16: el algoritmo debe coincidir con el de Google Authenticator (vectores del RFC 6238, SHA-1). */
class TotpTest {

    /** Secreto del RFC: "12345678901234567890" en Base32. */
    private static final String SECRETO_RFC = Totp.base32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    @Test
    void generaLosCodigosDelRfc6238() {
        assertThat(SECRETO_RFC).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        // El RFC publica 8 dígitos (94287082, 07081804, 89005924); las apps usan los 6 últimos
        assertThat(Totp.codigo(SECRETO_RFC, Instant.ofEpochSecond(59))).isEqualTo("287082");
        assertThat(Totp.codigo(SECRETO_RFC, Instant.ofEpochSecond(1111111109))).isEqualTo("081804");
        assertThat(Totp.codigo(SECRETO_RFC, Instant.ofEpochSecond(1234567890))).isEqualTo("005924");
    }

    @Test
    void aceptaElCodigoActualYElDelIntervaloVecino() {
        Instant ahora = Instant.ofEpochSecond(1_800_000_000L);
        String actual = Totp.codigo(SECRETO_RFC, ahora);
        String anterior = Totp.codigo(SECRETO_RFC, ahora.minusSeconds(30));

        assertThat(Totp.verificar(SECRETO_RFC, actual, ahora, null)).hasValue(ahora.getEpochSecond() / 30);
        assertThat(Totp.verificar(SECRETO_RFC, anterior, ahora, null)).isPresent();
        assertThat(Totp.verificar(SECRETO_RFC, "12 34 56".replace(" ", ""), ahora, null)).isEmpty();
    }

    @Test
    void rechazaCodigosViejosMalFormadosOReutilizados() {
        Instant ahora = Instant.ofEpochSecond(1_800_000_000L);
        String viejo = Totp.codigo(SECRETO_RFC, ahora.minusSeconds(120));
        String actual = Totp.codigo(SECRETO_RFC, ahora);
        long paso = ahora.getEpochSecond() / 30;

        assertThat(Totp.verificar(SECRETO_RFC, viejo, ahora, null)).isEmpty();
        assertThat(Totp.verificar(SECRETO_RFC, "abc123", ahora, null)).isEmpty();
        assertThat(Totp.verificar(SECRETO_RFC, null, ahora, null)).isEmpty();
        // Ya usado: el mismo intervalo no vuelve a servir
        assertThat(Totp.verificar(SECRETO_RFC, actual, ahora, paso)).isEmpty();
    }

    @Test
    void generaSecretosDistintosYUnaUriParaElQr() {
        String a = Totp.generarSecreto();
        String b = Totp.generarSecreto();

        assertThat(a).hasSize(32).matches("[A-Z2-7]+").isNotEqualTo(b);
        assertThat(Totp.desdeBase32(a)).hasSize(20);
        assertThat(Totp.uri("admin", a))
                .startsWith("otpauth://totp/PhishGuard%20Peru:admin?secret=" + a)
                .contains("issuer=PhishGuard%20Peru");
    }
}
