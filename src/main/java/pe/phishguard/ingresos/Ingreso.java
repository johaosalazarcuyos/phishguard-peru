package pe.phishguard.ingresos;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.phishguard.lectura.Billetera;

import java.math.BigDecimal;
import java.time.Instant;

/** Ingreso de dinero que el celular del negocio vio en una notificación de Yape o Plin. */
@Entity
@Table(name = "ingreso")
public class Ingreso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long dispositivoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, columnDefinition = "varchar(10)")
    private Billetera billetera;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(length = 120)
    private String pagador;

    /** Momento en que llegó la notificación al celular. */
    @Column(nullable = false)
    private Instant recibidoEn;

    @Column(nullable = false)
    private Instant registradoEn;

    @Column(nullable = false, length = 120)
    private String appOrigen;

    @Column(nullable = false, unique = true, length = 64)
    private String huella;

    /** Comprobante que este ingreso verificó. Un ingreso verifica un solo comprobante. */
    @Column(unique = true)
    private Long comprobanteId;

    private Instant conciliadoEn;

    protected Ingreso() {
    }

    Ingreso(Long dispositivoId, Billetera billetera, BigDecimal monto, String pagador, Instant recibidoEn,
            Instant registradoEn, String appOrigen, String huella) {
        this.dispositivoId = dispositivoId;
        this.billetera = billetera;
        this.monto = monto;
        this.pagador = pagador;
        this.recibidoEn = recibidoEn;
        this.registradoEn = registradoEn;
        this.appOrigen = appOrigen;
        this.huella = huella;
    }

    void conciliar(Long comprobanteId, Instant ahora) {
        this.comprobanteId = comprobanteId;
        this.conciliadoEn = ahora;
    }

    public boolean estaConciliado() {
        return comprobanteId != null;
    }

    public Long getId() { return id; }
    public Long getDispositivoId() { return dispositivoId; }
    public Billetera getBilletera() { return billetera; }
    public BigDecimal getMonto() { return monto; }
    public String getPagador() { return pagador; }
    public Instant getRecibidoEn() { return recibidoEn; }
    public Instant getRegistradoEn() { return registradoEn; }
    public String getAppOrigen() { return appOrigen; }
    public Long getComprobanteId() { return comprobanteId; }
    public Instant getConciliadoEn() { return conciliadoEn; }
}
