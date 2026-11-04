package pe.phishguard.consulta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import pe.phishguard.analisis.NivelRiesgo;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Mensaje, enlace o captura sospechosa enviada por un trabajador (HU-03), con su nivel de riesgo (HU-14).
 */
@Entity
@Table(name = "consulta")
public class Consulta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 128)
    private String waMessageId;

    @Column(length = 20)
    private String telefono;

    @Column(length = 64)
    private String userId;

    @Column(length = 120)
    private String nombreRemitente;

    @Column(nullable = false)
    private Instant recibidoEn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, columnDefinition = "varchar(10)")
    private TipoConsulta tipo;

    @Lob
    private String texto;

    /** Enlaces encontrados, uno por línea. */
    @Column(length = 3100)
    private String enlaces;

    /** Si es una captura, comprobante (registro de imagen) donde quedó guardado el archivo. */
    private Long comprobanteId;

    /** Resultado del análisis al registrarla (HU-09, HU-10, HU-14). Nulo en consultas anteriores al análisis. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20, columnDefinition = "varchar(20)")
    private NivelRiesgo nivelRiesgo;

    protected Consulta() {
    }

    public Consulta(String waMessageId, String telefono, String userId, String nombreRemitente, Instant recibidoEn,
                    TipoConsulta tipo, String texto, List<String> enlaces, Long comprobanteId) {
        this.waMessageId = waMessageId;
        this.telefono = telefono;
        this.userId = userId;
        this.nombreRemitente = nombreRemitente;
        this.recibidoEn = recibidoEn;
        this.tipo = tipo;
        this.texto = texto;
        this.enlaces = enlaces.isEmpty() ? null : String.join("\n", enlaces);
        this.comprobanteId = comprobanteId;
    }

    public String codigo() {
        return "PM-%06d".formatted(id);
    }

    public List<String> listaEnlaces() {
        return enlaces == null ? List.of() : Arrays.asList(enlaces.split("\n"));
    }

    public void registrarNivelRiesgo(NivelRiesgo nivel) {
        this.nivelRiesgo = nivel;
    }

    public Long getId() { return id; }
    public String getWaMessageId() { return waMessageId; }
    public String getTelefono() { return telefono; }
    public String getUserId() { return userId; }
    public String getNombreRemitente() { return nombreRemitente; }
    public Instant getRecibidoEn() { return recibidoEn; }
    public TipoConsulta getTipo() { return tipo; }
    public String getTexto() { return texto; }
    public Long getComprobanteId() { return comprobanteId; }
    public NivelRiesgo getNivelRiesgo() { return nivelRiesgo; }
}
