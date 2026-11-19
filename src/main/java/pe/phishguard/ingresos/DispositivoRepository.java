package pe.phishguard.ingresos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DispositivoRepository extends JpaRepository<Dispositivo, Long> {

    Optional<Dispositivo> findByTokenHashAndActivoTrue(String tokenHash);

    Optional<Dispositivo> findByCodigoHash(String codigoHash);

    List<Dispositivo> findAllByOrderByActivoDescCreadoEnDesc();

    boolean existsByActivoTrueAndTokenHashNotNull();
}
