package pe.phishguard.ingresos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Celular del negocio con la app PhishGuard (agente móvil). Se vincula con un código de un solo uso que genera un
 * administrador en el panel; a cambio recibe un token propio. Del código y del token solo se guarda el hash.
 */
@Entity
@Table(name = "dispositivo")
public class Dispositivo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(nullable = false, length = 40)
    private String creadoPor;

    @Column(nullable = false)
    private Instant creadoEn;

    @Column(length = 64)
    private String codigoHash;

    private Instant codigoExpira;

    @Column(length = 64, unique = true)
    private String tokenHash;

    private Instant vinculadoEn;

    @Column(length = 80)
    private String modelo;

    private Instant ultimoContacto;

    @Column(nullable = false)
    private boolean activo;

    protected Dispositivo() {
    }

    Dispositivo(String nombre, String creadoPor, String codigoHash, Instant codigoExpira, Instant ahora) {
        this.nombre = nombre;
        this.creadoPor = creadoPor;
        this.codigoHash = codigoHash;
        this.codigoExpira = codigoExpira;
        this.creadoEn = ahora;
        this.activo = true;
    }

    boolean codigoVigente(Instant ahora) {
        return activo && codigoHash != null && tokenHash == null && codigoExpira != null && ahora.isBefore(codigoExpira);
    }

    /** El código se consume: no puede volver a usarse. */
    void vincular(String tokenHash, String modelo, Instant ahora) {
        this.tokenHash = tokenHash;
        this.modelo = modelo;
        this.vinculadoEn = ahora;
        this.ultimoContacto = ahora;
        this.codigoHash = null;
        this.codigoExpira = null;
    }

    void registrarContacto(Instant ahora) {
        this.ultimoContacto = ahora;
    }

    void revocar() {
        this.activo = false;
        this.codigoHash = null;
        this.codigoExpira = null;
    }

    public boolean estaVinculado() {
        return tokenHash != null;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public String getCreadoPor() { return creadoPor; }
    public Instant getCreadoEn() { return creadoEn; }
    public Instant getCodigoExpira() { return codigoExpira; }
    public Instant getVinculadoEn() { return vinculadoEn; }
    public String getModelo() { return modelo; }
    public Instant getUltimoContacto() { return ultimoContacto; }
    public boolean isActivo() { return activo; }
}
