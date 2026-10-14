package pe.phishguard.contacto;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;

@Service
public class ContactoService {

    private final ContactoRepository repository;
    private final Clock clock;

    public ContactoService(ContactoRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Registra el contacto y devuelve true si es la primera vez que escribe.
     *
     * @param clave BSUID o, si no hay, el teléfono del usuario
     */
    public boolean registrar(String clave) {
        var ahora = clock.instant();
        var existente = repository.findByClave(clave);
        if (existente.isPresent()) {
            existente.get().registrarContacto(ahora);
            repository.save(existente.get());
            return false;
        }
        try {
            repository.save(new Contacto(clave, ahora));
            return true;
        } catch (DataIntegrityViolationException e) {
            // Dos mensajes simultáneos del mismo usuario nuevo: el otro ya lo registró.
            return false;
        }
    }
}
