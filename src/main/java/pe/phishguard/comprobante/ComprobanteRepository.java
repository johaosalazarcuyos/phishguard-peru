package pe.phishguard.comprobante;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    boolean existsByWaMessageId(String waMessageId);
}
