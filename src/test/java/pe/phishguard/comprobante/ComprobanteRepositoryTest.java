package pe.phishguard.comprobante;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Comprueba con una base real (H2 en memoria) las búsquedas de repetidos de la HU-06. */
@DataJpaTest
class ComprobanteRepositoryTest {

    @Autowired
    private ComprobanteRepository repository;

    @Test
    void encuentraOtroComprobanteConElMismoNumeroDeOperacion() {
        var primero = repository.save(leido("wamid.1", "hash1", "26043158"));
        var segundo = repository.save(leido("wamid.2", "hash2", "26043158"));
        repository.save(leido("wamid.3", "hash3", "99999999"));

        assertThat(repository.findFirstByBilleteraAndNumeroOperacionAndIdNotOrderByIdAsc(
                Billetera.YAPE, "26043158", segundo.getId())).map(Comprobante::getId).contains(primero.getId());
        assertThat(repository.findFirstByBilleteraAndNumeroOperacionAndIdNotOrderByIdAsc(
                Billetera.PLIN, "26043158", segundo.getId())).isEmpty();
    }

    @Test
    void encuentraOtraImagenIdenticaPeroNoLaMisma() {
        var primero = repository.save(leido("wamid.1", "mismo-hash", "1"));
        var segundo = repository.save(leido("wamid.2", "mismo-hash", "2"));

        assertThat(repository.findFirstBySha256AndIdNotOrderByIdAsc("mismo-hash", segundo.getId()))
                .map(Comprobante::getId).contains(primero.getId());
        assertThat(repository.findFirstBySha256AndIdNotOrderByIdAsc("otro", segundo.getId())).isEmpty();
    }

    private static Comprobante leido(String waId, String hash, String operacion) {
        var c = new Comprobante(waId, "51987654321", null, "Rosa", Instant.now(), null);
        c.registrarArchivo("image/jpeg", 10, hash, waId + ".jpg");
        c.registrarLectura("texto", new DatosComprobante(Billetera.YAPE, new BigDecimal("50"), LocalDate.now(),
                null, null, "158", operacion, null));
        return c;
    }
}
