package pe.phishguard.consulta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ConsultaRepository extends JpaRepository<Consulta, Long> {

    Optional<Consulta> findByWaMessageId(String waMessageId);

    /** E06: consultas de un rango de fechas, de la más reciente a la más antigua. */
    List<Consulta> findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDescIdDesc(
            Instant desde, Instant hasta);

    /** HU-21: consulta creada a partir de una captura que no era comprobante. */
    Optional<Consulta> findFirstByComprobanteId(Long comprobanteId);

    long countByRecibidoEnGreaterThanEqual(Instant desde);
}
