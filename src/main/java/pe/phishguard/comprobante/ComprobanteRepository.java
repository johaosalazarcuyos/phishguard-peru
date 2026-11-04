package pe.phishguard.comprobante;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.phishguard.lectura.Billetera;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    boolean existsByWaMessageId(String waMessageId);

    /** HU-06: otro comprobante con el mismo número de operación en la misma billetera. */
    Optional<Comprobante> findFirstByBilleteraAndNumeroOperacionAndIdNotOrderByIdAsc(
            Billetera billetera, String numeroOperacion, Long id);

    /** HU-06: otra imagen idéntica (mismo hash). */
    Optional<Comprobante> findFirstBySha256AndIdNotOrderByIdAsc(String sha256, Long id);

    /** HU-08: última captura del mismo usuario (por BSUID o teléfono) que no se pudo leer o recibir. */
    Optional<Comprobante> findFirstByUserIdAndEstadoInAndRecibidoEnAfterAndIdNotOrderByIdDesc(
            String userId, Collection<EstadoComprobante> estados, Instant desde, Long id);

    Optional<Comprobante> findFirstByTelefonoAndEstadoInAndRecibidoEnAfterAndIdNotOrderByIdDesc(
            String telefono, Collection<EstadoComprobante> estados, Instant desde, Long id);
}
