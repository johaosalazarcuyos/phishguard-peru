package pe.phishguard.comprobante;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "comprobante")
public class Comprobante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id del mensaje en WhatsApp; único para no registrar dos veces un reintento de Meta. */
    @Column(nullable = false, unique = true, length = 128)
    private String waMessageId;

    /** Teléfono del trabajador (formato internacional sin +). Meta lo omite si el usuario tiene nombre de usuario. */
    @Column(length = 20)
    private String telefono;

    /** Identificador del usuario por negocio (BSUID), p. ej. "PE.1234567890123456". */
    @Column(length = 64)
    private String userId;

    @Column(length = 120)
    private String nombreRemitente;

    @Column(nullable = false)
    private Instant recibidoEn;

    @Column(length = 50)
    private String mimeType;

    private Long tamanoBytes;

    /** Hash del archivo; servirá para detectar comprobantes duplicados. */
    @Column(length = 64)
    private String sha256;

    @Column(length = 500)
    private String rutaArchivo;

    @Column(length = 1000)
    private String leyenda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoComprobante estado;

    @Column(length = 500)
    private String detalleError;

    protected Comprobante() {
    }

    public Comprobante(String waMessageId, String telefono, String userId, String nombreRemitente,
                       Instant recibidoEn, String leyenda) {
        this.waMessageId = waMessageId;
        this.telefono = telefono;
        this.userId = userId;
        this.nombreRemitente = nombreRemitente;
        this.recibidoEn = recibidoEn;
        this.leyenda = leyenda;
        this.estado = EstadoComprobante.RECIBIDO;
    }

    public void registrarArchivo(String mimeType, long tamanoBytes, String sha256, String rutaArchivo) {
        this.mimeType = mimeType;
        this.tamanoBytes = tamanoBytes;
        this.sha256 = sha256;
        this.rutaArchivo = rutaArchivo;
        this.estado = EstadoComprobante.RECIBIDO;
    }

    public void marcarError(String detalle) {
        this.estado = EstadoComprobante.ERROR_RECEPCION;
        this.detalleError = detalle == null ? null : detalle.substring(0, Math.min(detalle.length(), 500));
    }

    /** Código corto que se muestra al trabajador para referirse a la consulta. */
    public String codigo() {
        return "PG-%06d".formatted(id);
    }

    public Long getId() { return id; }
    public String getWaMessageId() { return waMessageId; }
    public String getTelefono() { return telefono; }
    public String getUserId() { return userId; }
    public String getNombreRemitente() { return nombreRemitente; }
    public Instant getRecibidoEn() { return recibidoEn; }
    public String getMimeType() { return mimeType; }
    public Long getTamanoBytes() { return tamanoBytes; }
    public String getSha256() { return sha256; }
    public String getRutaArchivo() { return rutaArchivo; }
    public String getLeyenda() { return leyenda; }
    public EstadoComprobante getEstado() { return estado; }
    public String getDetalleError() { return detalleError; }
}
