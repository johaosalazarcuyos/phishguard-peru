package pe.phishguard.acceso;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** HU-17: enlace de recuperación de un solo uso. Solo se guarda el hash SHA-256 del token. */
@Entity
@Table(name = "token_recuperacion")
public class TokenRecuperacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long administradorId;

    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private Instant creadoEn;

    @Column(nullable = false)
    private Instant expiraEn;

    private Instant usadoEn;

    protected TokenRecuperacion() {
    }

    public TokenRecuperacion(Long administradorId, String tokenHash, Instant creadoEn, Instant expiraEn) {
        this.administradorId = administradorId;
        this.tokenHash = tokenHash;
        this.creadoEn = creadoEn;
        this.expiraEn = expiraEn;
    }

    public boolean vigente(Instant ahora) {
        return usadoEn == null && expiraEn.isAfter(ahora);
    }

    void usar(Instant ahora) {
        this.usadoEn = ahora;
    }

    public Long getId() { return id; }
    public Long getAdministradorId() { return administradorId; }
    public String getTokenHash() { return tokenHash; }
    public Instant getCreadoEn() { return creadoEn; }
    public Instant getExpiraEn() { return expiraEn; }
    public Instant getUsadoEn() { return usadoEn; }
}
