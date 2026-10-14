package pe.phishguard.contacto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Usuario que escribió al asistente. Solo se usa para saber si es su primer contacto (HU-01).
 */
@Entity
@Table(name = "contacto")
public class Contacto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador por negocio (BSUID) si Meta lo envía; si no, el teléfono. */
    @Column(nullable = false, unique = true, length = 64)
    private String clave;

    @Column(nullable = false)
    private Instant primerContacto;

    @Column(nullable = false)
    private Instant ultimoContacto;

    protected Contacto() {
    }

    public Contacto(String clave, Instant ahora) {
        this.clave = clave;
        this.primerContacto = ahora;
        this.ultimoContacto = ahora;
    }

    public void registrarContacto(Instant ahora) {
        this.ultimoContacto = ahora;
    }

    public String getClave() { return clave; }
    public Instant getPrimerContacto() { return primerContacto; }
    public Instant getUltimoContacto() { return ultimoContacto; }
}
