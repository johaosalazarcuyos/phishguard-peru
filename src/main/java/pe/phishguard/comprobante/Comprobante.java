package pe.phishguard.comprobante;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;
import pe.phishguard.lectura.ExtractorEnlaces;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Entity
@Table(name = "comprobante")
public class Comprobante {

    private static final int PALABRAS_MINIMAS_CAPTURA = 6;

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
    @Column(nullable = false, length = 30, columnDefinition = "varchar(30)")
    private EstadoComprobante estado;

    @Column(length = 500)
    private String detalleError;

    // --- Datos visibles leídos por OCR (HU-05). Lo que muestra la imagen, no una confirmación del pago. ---

    @Lob
    private String textoOcr;

    @Enumerated(EnumType.STRING)
    @Column(length = 10, columnDefinition = "varchar(10)")
    private Billetera billetera;

    @Column(precision = 12, scale = 2)
    private BigDecimal monto;

    private LocalDate fechaOperacion;

    private LocalTime horaOperacion;

    @Column(length = 120)
    private String destinatario;

    @Column(length = 3)
    private String codigoSeguridad;

    @Column(length = 20)
    private String numeroOperacion;

    @Column(length = 3)
    private String celularParcial;

    /** HU-08: comprobante ilegible del mismo usuario que esta captura vuelve a enviar. */
    private Long reenvioDe;

    /** Inconsistencias detectadas (HU-06), una por línea con el formato "TIPO|detalle". */
    @Column(length = 1500)
    private String senales;

    protected Comprobante() {
    }

    public void registrarSenales(List<Senal> lista) {
        this.senales = lista.isEmpty() ? null : lista.stream()
                .map(s -> s.tipo().name() + "|" + s.detalle())
                .collect(Collectors.joining("\n"));
    }

    public List<Senal> listaSenales() {
        if (senales == null || senales.isBlank()) {
            return List.of();
        }
        return Arrays.stream(senales.split("\n"))
                .map(linea -> linea.split("\\|", 2))
                .map(p -> new Senal(Senal.Tipo.valueOf(p[0]), p.length > 1 ? p[1] : ""))
                .toList();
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

    public void registrarLectura(String texto, DatosComprobante datos) {
        this.textoOcr = texto;
        this.billetera = datos.billetera();
        this.monto = datos.monto();
        this.fechaOperacion = datos.fecha();
        this.horaOperacion = datos.hora();
        this.destinatario = datos.destinatario();
        this.codigoSeguridad = datos.codigoSeguridad();
        this.numeroOperacion = datos.numeroOperacion();
        this.celularParcial = datos.celularParcial();
        this.estado = clasificar(texto, datos);
    }

    /**
     * Distingue un comprobante mal leído de la captura de un mensaje:
     * <ul>
     *   <li>Con enlace y sin n.° de operación ni código de seguridad → captura (los SMS fraudulentos suelen citar montos).</li>
     *   <li>Sin ningún dato de pago y con bastante texto → captura (un comprobante ilegible deja poco texto).</li>
     * </ul>
     */
    private static EstadoComprobante clasificar(String texto, DatosComprobante datos) {
        if (datos.esSuficiente()) {
            return EstadoComprobante.LEIDO;
        }
        boolean identificaOperacion = datos.numeroOperacion() != null || datos.codigoSeguridad() != null;
        if (!identificaOperacion && ExtractorEnlaces.contieneEnlace(texto)) {
            return EstadoComprobante.NO_ES_COMPROBANTE;
        }
        boolean pareceComprobante = identificaOperacion || datos.billetera() != null || datos.monto() != null;
        return pareceComprobante || palabrasLegibles(texto) < PALABRAS_MINIMAS_CAPTURA
                ? EstadoComprobante.LECTURA_INSUFICIENTE
                : EstadoComprobante.NO_ES_COMPROBANTE;
    }

    /** Palabras con al menos dos letras latinas: la "basura" que devuelve el OCR con una imagen borrosa no cuenta. */
    static int palabrasLegibles(String texto) {
        if (texto == null || texto.isBlank()) {
            return 0;
        }
        return (int) Arrays.stream(texto.trim().split("\\s+"))
                .filter(p -> p.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN
                        && Character.isLetter(c)).count() >= 2)
                .count();
    }

    public void registrarReenvioDe(Long comprobanteAnteriorId) {
        this.reenvioDe = comprobanteAnteriorId;
    }

    /** HU-08: datos clave que no se pudieron leer, para pedir una captura mejor. */
    public List<String> datosFaltantes() {
        var faltan = new ArrayList<String>();
        if (monto == null) {
            faltan.add("el monto");
        }
        if (fechaOperacion == null) {
            faltan.add("la fecha");
        }
        if (numeroOperacion == null && codigoSeguridad == null) {
            faltan.add("el N.° de operación");
        }
        return faltan;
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
    public String getTextoOcr() { return textoOcr; }
    public Billetera getBilletera() { return billetera; }
    public BigDecimal getMonto() { return monto; }
    public LocalDate getFechaOperacion() { return fechaOperacion; }
    public LocalTime getHoraOperacion() { return horaOperacion; }
    public String getDestinatario() { return destinatario; }
    public String getCodigoSeguridad() { return codigoSeguridad; }
    public String getNumeroOperacion() { return numeroOperacion; }
    public String getCelularParcial() { return celularParcial; }
    public Long getReenvioDe() { return reenvioDe; }
}
