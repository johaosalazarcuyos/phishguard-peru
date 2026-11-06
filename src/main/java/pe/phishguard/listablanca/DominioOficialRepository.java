package pe.phishguard.listablanca;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DominioOficialRepository extends JpaRepository<DominioOficial, Long> {

    List<DominioOficial> findByActivoTrueOrderByIdAsc();

    List<DominioOficial> findAllByOrderByActivoDescEntidadAscIdAsc();

    List<DominioOficial> findByDominioAndActivoTrue(String dominio);
}
