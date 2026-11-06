package pe.phishguard.auditoria;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Evento auditado. Es inmutable: no tiene métodos para modificarlo y el repositorio no expone borrados.
 */
@Entity
@Table(name = "auditoria")
public class Auditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant fecha;

    @Column(nullable = false, length = 40)
    private String usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private CategoriaAuditoria categoria;

    @Column(nullable = false, length = 40)
    private String accion;

    @Column(length = 120)
    private String objetivo;

    @Column(length = 1000)
    private String detalle;

    @Column(length = 64)
    private String ip;

    protected Auditoria() {
    }

    public Auditoria(Instant fecha, String usuario, CategoriaAuditoria categoria, String accion, String objetivo,
                     String detalle, String ip) {
        this.fecha = fecha;
        this.usuario = recortar(usuario, 40);
        this.categoria = categoria;
        this.accion = accion;
        this.objetivo = recortar(objetivo, 120);
        this.detalle = recortar(detalle, 1000);
        this.ip = recortar(ip, 64);
    }

    private static String recortar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max);
    }

    public Long getId() { return id; }
    public Instant getFecha() { return fecha; }
    public String getUsuario() { return usuario; }
    public CategoriaAuditoria getCategoria() { return categoria; }
    public String getAccion() { return accion; }
    public String getObjetivo() { return objetivo; }
    public String getDetalle() { return detalle; }
    public String getIp() { return ip; }
}
