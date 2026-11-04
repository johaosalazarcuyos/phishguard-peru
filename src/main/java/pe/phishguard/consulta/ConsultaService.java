package pe.phishguard.consulta;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import pe.phishguard.analisis.Analisis;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.lectura.ExtractorEnlaces;

import java.time.Instant;
import java.util.Optional;

/**
 * HU-03: registra mensajes, enlaces y capturas sospechosas, junto con su nivel de riesgo (HU-14).
 */
@Service
public class ConsultaService {

    private final ConsultaRepository repository;

    public ConsultaService(ConsultaRepository repository) {
        this.repository = repository;
    }

    /** Vacío si el mensaje ya se había registrado (reintento de Meta). */
    public Optional<Consulta> registrarTexto(String waMessageId, String telefono, String userId,
                                             String nombreRemitente, Instant recibidoEn, String texto) {
        var enlaces = ExtractorEnlaces.extraer(texto);
        var tipo = enlaces.isEmpty() ? TipoConsulta.MENSAJE : TipoConsulta.ENLACE;
        return guardar(new Consulta(waMessageId, telefono, userId, nombreRemitente, recibidoEn, tipo,
                texto, enlaces, null));
    }

    /** Imagen que resultó no ser un comprobante: se registra como captura con el texto leído por OCR. */
    public Optional<Consulta> registrarCaptura(Comprobante imagen) {
        var enlaces = ExtractorEnlaces.extraer(imagen.getTextoOcr());
        return guardar(new Consulta(imagen.getWaMessageId(), imagen.getTelefono(), imagen.getUserId(),
                imagen.getNombreRemitente(), imagen.getRecibidoEn(), TipoConsulta.CAPTURA,
                imagen.getTextoOcr(), enlaces, imagen.getId()));
    }

    private Optional<Consulta> guardar(Consulta consulta) {
        consulta.registrarNivelRiesgo(Analisis.consulta(consulta.getTexto(), consulta.listaEnlaces()).nivel());
        if (repository.findByWaMessageId(consulta.getWaMessageId()).isPresent()) {
            return Optional.empty();
        }
        try {
            return Optional.of(repository.save(consulta));
        } catch (DataIntegrityViolationException e) {
            if (repository.findByWaMessageId(consulta.getWaMessageId()).isPresent()) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
