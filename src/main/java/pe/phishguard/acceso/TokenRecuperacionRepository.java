package pe.phishguard.acceso;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TokenRecuperacionRepository extends JpaRepository<TokenRecuperacion, Long> {

    Optional<TokenRecuperacion> findByTokenHash(String tokenHash);

    long countByAdministradorIdAndCreadoEnAfter(Long administradorId, Instant desde);

    List<TokenRecuperacion> findByAdministradorIdAndUsadoEnIsNull(Long administradorId);
}
