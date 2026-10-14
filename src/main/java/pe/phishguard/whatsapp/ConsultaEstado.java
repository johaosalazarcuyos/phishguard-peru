package pe.phishguard.whatsapp;

import org.springframework.stereotype.Component;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.consulta.ConsultaRepository;
import pe.phishguard.whatsapp.ClasificadorTexto.CodigoConsultado;

import java.util.Objects;

/**
 * HU-04: responde por el estado de un comprobante (PG) o consulta (PM). Solo muestra registros del mismo usuario.
 */
@Component
public class ConsultaEstado {

    private final ComprobanteRepository comprobantes;
    private final ConsultaRepository consultas;

    public ConsultaEstado(ComprobanteRepository comprobantes, ConsultaRepository consultas) {
        this.comprobantes = comprobantes;
        this.consultas = consultas;
    }

    public String responder(CodigoConsultado codigo, Destinatario solicitante) {
        if ("PG".equals(codigo.prefijo())) {
            return comprobantes.findById(codigo.id())
                    .filter(c -> esDelMismoUsuario(c.getTelefono(), c.getUserId(), solicitante))
                    .map(Mensajes::estadoComprobante)
                    .orElse(Mensajes.CODIGO_NO_ENCONTRADO);
        }
        return consultas.findById(codigo.id())
                .filter(c -> esDelMismoUsuario(c.getTelefono(), c.getUserId(), solicitante))
                .map(Mensajes::estadoConsulta)
                .orElse(Mensajes.CODIGO_NO_ENCONTRADO);
    }

    /** Coincide por BSUID si ambos lo tienen; si no, por teléfono. */
    static boolean esDelMismoUsuario(String telefono, String userId, Destinatario solicitante) {
        if (Destinatario.tieneTexto(userId) && Destinatario.tieneTexto(solicitante.userId())) {
            return userId.equals(solicitante.userId());
        }
        return Destinatario.tieneTexto(telefono) && Objects.equals(telefono, solicitante.telefono());
    }
}
