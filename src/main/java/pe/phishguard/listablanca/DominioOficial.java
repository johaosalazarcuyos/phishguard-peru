package pe.phishguard.listablanca;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Dominio oficial de una entidad (HU-22, HU-23). Retirarlo lo desactiva sin borrarlo (HU-24):
 * la fila conserva quién lo registró, con qué fuente, quién lo retiró y por qué.
 */
@Entity
@Table(name = "dominio_oficial")
public class DominioOficial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String entidad;

    @Column(nullable = false, length = 253)
    private String dominio;

    /** Cómo aparece el nombre de la entidad en dominios y mensajes, separadas por comas ("viabcp,bcp"). */
    @Column(length = 200)
    private String palabrasClave;

    /** Evidencia de la verificación: dónde se confirmó que el dominio es oficial. */
    @Column(nullable = false, length = 500)
    private String fuente;

    @Column(nullable = false)
    private boolean activo;

    @Column(nullable = false, length = 40)
    private String registradoPor;

    @Column(nullable = false)
    private Instant registradoEn;

    @Column(length = 40)
    private String retiradoPor;

    private Instant retiradoEn;

    @Column(length = 500)
    private String motivoRetiro;

    protected DominioOficial() {
    }

    public DominioOficial(String entidad, String dominio, String palabrasClave, String fuente, String registradoPor,
                          Instant registradoEn) {
        this.entidad = entidad;
        this.dominio = dominio;
        this.palabrasClave = palabrasClave;
        this.fuente = fuente;
        this.activo = true;
        this.registradoPor = registradoPor;
        this.registradoEn = registradoEn;
    }

    void retirar(String usuario, Instant ahora, String motivo) {
        this.activo = false;
        this.retiradoPor = usuario;
        this.retiradoEn = ahora;
        this.motivoRetiro = motivo;
    }

    public List<String> listaPalabrasClave() {
        return palabrasClave == null || palabrasClave.isBlank() ? List.of()
                : Arrays.stream(palabrasClave.split(",")).map(String::trim).filter(p -> !p.isEmpty()).toList();
    }

    public Long getId() { return id; }
    public String getEntidad() { return entidad; }
    public String getDominio() { return dominio; }
    public String getPalabrasClave() { return palabrasClave; }
    public String getFuente() { return fuente; }
    public boolean isActivo() { return activo; }
    public String getRegistradoPor() { return registradoPor; }
    public Instant getRegistradoEn() { return registradoEn; }
    public String getRetiradoPor() { return retiradoPor; }
    public Instant getRetiradoEn() { return retiradoEn; }
    public String getMotivoRetiro() { return motivoRetiro; }
}
