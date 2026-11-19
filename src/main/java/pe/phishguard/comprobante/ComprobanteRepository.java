package pe.phishguard.comprobante;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.phishguard.lectura.Billetera;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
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

    /** E06: comprobantes de un rango de fechas, del más reciente al más antiguo. */
    List<Comprobante> findByRecibidoEnGreaterThanEqualAndRecibidoEnLessThanOrderByRecibidoEnDescIdDesc(
            Instant desde, Instant hasta);

    /** HU-21: capturas que reemplazaron a esta (HU-08). */
    List<Comprobante> findByReenvioDeOrderByIdAsc(Long id);

    long countByRecibidoEnGreaterThanEqual(Instant desde);

    /** Agente móvil: comprobantes recientes del mismo monto, para verificarlos con un ingreso que acaba de llegar. */
    List<Comprobante> findByMontoAndRecibidoEnAfterOrderByRecibidoEnDesc(java.math.BigDecimal monto, Instant desde);
}
