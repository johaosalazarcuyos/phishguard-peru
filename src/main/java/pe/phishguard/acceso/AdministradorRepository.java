package pe.phishguard.acceso;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AdministradorRepository extends JpaRepository<Administrador, Long> {

    Optional<Administrador> findByUsuario(String usuario);

    List<Administrador> findAllByOrderByUsuarioAsc();

    long countByRolAndActivoTrue(Rol rol);
}
