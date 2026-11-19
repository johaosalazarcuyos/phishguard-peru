package pe.phishguard.ingresos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface IngresoRepository extends JpaRepository<Ingreso, Long> {

    boolean existsByHuella(String huella);

    /** Ingresos del mismo monto, aún sin comprobante, dentro de una ventana de tiempo. */
    List<Ingreso> findByMontoAndComprobanteIdIsNullAndRecibidoEnBetween(BigDecimal monto, Instant desde, Instant hasta);

    Optional<Ingreso> findByComprobanteId(Long comprobanteId);

    List<Ingreso> findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDesc(Instant desde,
                                                                                            Instant hasta);
}
