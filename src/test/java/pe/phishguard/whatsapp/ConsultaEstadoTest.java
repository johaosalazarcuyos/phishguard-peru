package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.consulta.ConsultaRepository;
import pe.phishguard.whatsapp.ClasificadorTexto.CodigoConsultado;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConsultaEstadoTest {

    private final ComprobanteRepository comprobantes = mock(ComprobanteRepository.class);
    private final ConsultaEstado consultaEstado = new ConsultaEstado(comprobantes, mock(ConsultaRepository.class));

    @Test
    void muestraElEstadoDeUnComprobantePropio() throws Exception {
        when(comprobantes.findById(66L)).thenReturn(Optional.of(comprobante("51987654321", "PE.1", 66L)));

        String respuesta = consultaEstado.responder(new CodigoConsultado("PG", 66), new Destinatario(null, "PE.1"));

        assertThat(respuesta).contains("PG-000066").contains("Recibido");
    }

    @Test
    void noMuestraComprobantesDeOtroUsuario() throws Exception {
        when(comprobantes.findById(66L)).thenReturn(Optional.of(comprobante("51987654321", "PE.1", 66L)));

        String respuesta = consultaEstado.responder(new CodigoConsultado("PG", 66), new Destinatario("51900000000", "PE.2"));

        assertThat(respuesta).isEqualTo(Mensajes.CODIGO_NO_ENCONTRADO);
    }

    @Test
    void codigoInexistente() {
        when(comprobantes.findById(9L)).thenReturn(Optional.empty());

        assertThat(consultaEstado.responder(new CodigoConsultado("PG", 9), new Destinatario("51987654321", null)))
                .isEqualTo(Mensajes.CODIGO_NO_ENCONTRADO);
    }

    @ParameterizedTest
    @CsvSource({"PG-000066, PG, 66", "estado pg 66, PG, 66", "PM-4, PM, 4", "¿Cómo va PG-000012?, PG, 12"})
    void reconoceCodigosEnElTexto(String texto, String prefijo, long id) {
        assertThat(ClasificadorTexto.codigoConsultado(texto)).contains(new CodigoConsultado(prefijo, id));
    }

    @Test
    void noConfundeUnMensajeLargoConUnaConsultaDeEstado() {
        assertThat(ClasificadorTexto.codigoConsultado("el cliente dice que pagó con PG-000012 pero no le creo nada")).isEmpty();
    }

    private static Comprobante comprobante(String telefono, String userId, long id) throws Exception {
        Comprobante c = new Comprobante("wamid.X", telefono, userId, "Rosa", Instant.now(), null);
        Field f = Comprobante.class.getDeclaredField("id");
        f.setAccessible(true);
        f.set(c, id);
        return c;
    }
}
