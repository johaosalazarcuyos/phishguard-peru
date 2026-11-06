package pe.phishguard.acceso;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;

/** Usuario del panel (HU-15). La contraseña se guarda con BCrypt; el secreto TOTP, solo tras confirmarlo (HU-16). */
@Entity
@Table(name = "administrador")
public class Administrador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String usuario;

    @Column(nullable = false, length = 120)
    private String nombre;

    /** Para enviar el enlace de recuperación por WhatsApp (HU-17). */
    @Column(length = 20)
    private String telefono;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private Rol rol;

    @Column(nullable = false)
    private boolean activo;

    @Column(length = 64)
    private String totpSecreto;

    /** Último intervalo TOTP aceptado: el mismo código no sirve dos veces. */
    private Long totpUltimoPaso;

    @Column(nullable = false)
    private int intentosFallidos;

    private Instant bloqueadoHasta;

    @Column(nullable = false)
    private Instant creadoEn;

    private Instant ultimoAcceso;

    /** La contraseña actual es temporal (la generó otro administrador): hay que cambiarla al entrar. */
    @Column(nullable = false)
    private boolean debeCambiarPassword;

    /** Las sesiones iniciadas antes de este instante ya no valen (desactivación, cambio de rol o de contraseña). */
    private Instant sesionesValidasDesde;

    protected Administrador() {
    }

    public Administrador(String usuario, String nombre, String telefono, String passwordHash, Rol rol,
                         Instant creadoEn) {
        this.usuario = usuario;
        this.nombre = nombre;
        this.telefono = telefono;
        this.passwordHash = passwordHash;
        this.rol = rol;
        this.activo = true;
        this.creadoEn = creadoEn;
    }

    public boolean bloqueado(Instant ahora) {
        return bloqueadoHasta != null && bloqueadoHasta.isAfter(ahora);
    }

    /** @return true si con este fallo la cuenta quedó bloqueada */
    boolean registrarFallo(Instant ahora, int maximo, Duration bloqueo) {
        intentosFallidos++;
        if (intentosFallidos >= maximo) {
            intentosFallidos = 0;
            bloqueadoHasta = ahora.plus(bloqueo);
            return true;
        }
        return false;
    }

    void registrarAcceso(Instant ahora) {
        intentosFallidos = 0;
        bloqueadoHasta = null;
        ultimoAcceso = ahora;
    }

    void cambiarPassword(String nuevoHash) {
        this.passwordHash = nuevoHash;
        this.intentosFallidos = 0;
        this.bloqueadoHasta = null;
        this.debeCambiarPassword = false;
    }

    /** Alta o restablecimiento por otro administrador: contraseña temporal y un 2FA nuevo. */
    void asignarPasswordTemporal(String hashTemporal, Instant ahora) {
        this.passwordHash = hashTemporal;
        this.debeCambiarPassword = true;
        this.totpSecreto = null;
        this.totpUltimoPaso = null;
        this.intentosFallidos = 0;
        this.bloqueadoHasta = null;
        this.sesionesValidasDesde = ahora;
    }

    void desactivar(Instant ahora) {
        this.activo = false;
        this.sesionesValidasDesde = ahora;
    }

    void reactivar() {
        this.activo = true;
    }

    void desbloquear() {
        this.intentosFallidos = 0;
        this.bloqueadoHasta = null;
    }

    void cambiarRol(Rol nuevo, Instant ahora) {
        this.rol = nuevo;
        this.sesionesValidasDesde = ahora;
    }

    void cerrarSesiones(Instant ahora) {
        this.sesionesValidasDesde = ahora;
    }

    /** ¿Una sesión iniciada en {@code inicio} sigue valiendo? */
    public boolean sesionVigente(Instant inicio) {
        return activo && (sesionesValidasDesde == null || (inicio != null && !inicio.isBefore(sesionesValidasDesde)));
    }

    void activarTotp(String secreto, long paso) {
        this.totpSecreto = secreto;
        this.totpUltimoPaso = paso;
    }

    void usarPasoTotp(long paso) {
        this.totpUltimoPaso = paso;
    }

    public boolean tieneTotp() {
        return totpSecreto != null;
    }

    public Long getId() { return id; }
    public String getUsuario() { return usuario; }
    public String getNombre() { return nombre; }
    public String getTelefono() { return telefono; }
    public String getPasswordHash() { return passwordHash; }
    public Rol getRol() { return rol; }
    public boolean isActivo() { return activo; }
    public String getTotpSecreto() { return totpSecreto; }
    public Long getTotpUltimoPaso() { return totpUltimoPaso; }
    public int getIntentosFallidos() { return intentosFallidos; }
    public Instant getBloqueadoHasta() { return bloqueadoHasta; }
    public Instant getCreadoEn() { return creadoEn; }
    public Instant getUltimoAcceso() { return ultimoAcceso; }
    public boolean isDebeCambiarPassword() { return debeCambiarPassword; }
    public Instant getSesionesValidasDesde() { return sesionesValidasDesde; }
}
