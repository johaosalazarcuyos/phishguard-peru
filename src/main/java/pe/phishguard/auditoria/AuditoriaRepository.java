package pe.phishguard.auditoria;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import java.util.List;

/** Solo inserción y lectura: la auditoría no se edita ni se borra desde la aplicación. */
public interface AuditoriaRepository extends Repository<Auditoria, Long> {

    Auditoria save(Auditoria auditoria);

    Page<Auditoria> findAllByOrderByFechaDescIdDesc(Pageable pageable);

    Page<Auditoria> findByCategoriaOrderByFechaDescIdDesc(CategoriaAuditoria categoria, Pageable pageable);

    List<Auditoria> findByObjetivoOrderByFechaDescIdDesc(String objetivo);

    long count();
}
