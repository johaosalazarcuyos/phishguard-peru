package pe.phishguard.analisis;

import org.junit.jupiter.api.Test;
import pe.phishguard.analisis.SenalRiesgo.Tipo;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.comprobante.Senal;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnalisisTest {

    @Test
    void mensajeQueDiceSerDeUnaEntidadConEnlaceAjenoEsRiesgoAlto() {
        var r = Analisis.consulta("SUNAT le informa: tiene una deuda. Pague en pagos-tributarios.com",
                List.of("pagos-tributarios.com"));

        assertThat(r.nivel()).isEqualTo(NivelRiesgo.ALTO);
        assertThat(r.senalesTexto().getFirst().tipo()).isEqualTo(Tipo.SUPLANTACION);
        assertThat(r.senalesTexto().getFirst().detalle()).contains("SUNAT").contains("sunat.gob.pe");
    }

    @Test
    void noRepiteLaSuplantacionSiElDominioYaImitaALaEntidad() {
        var r = Analisis.consulta("Yape: valida tu cuenta en yape-validacion.online", List.of("yape-validacion.online"));

        assertThat(r.nivel()).isEqualTo(NivelRiesgo.ALTO);
        assertThat(r.senalesTexto()).extracting(SenalRiesgo::tipo).doesNotContain(Tipo.SUPLANTACION);
    }

    @Test
    void enlaceOficialSinSenalesEsRiesgoBajo() {
        var r = Analisis.consulta("Puedes consultar tu RUC en www.sunat.gob.pe", List.of("www.sunat.gob.pe"));

        assertThat(r.nivel()).isEqualTo(NivelRiesgo.BAJO);
    }

    @Test
    void sitioDesconocidoSinSenalesNoEsConcluyente() {
        var r = Analisis.consulta("mira el catálogo en mitiendita.com", List.of("mitiendita.com"));

        assertThat(r.nivel()).isEqualTo(NivelRiesgo.NO_CONCLUYENTE);
    }

    @Test
    void textoSinEnlaceNiSenalesNoEsConcluyente() {
        assertThat(Analisis.consulta("me pasas el precio de los polos por favor", List.of()).nivel())
                .isEqualTo(NivelRiesgo.NO_CONCLUYENTE);
    }

    @Test
    void unaSenalMediaEsRiesgoMedioYTresSonRiesgoAlto() {
        assertThat(Analisis.consulta("Tu cuenta fue bloqueada", List.of()).nivel()).isEqualTo(NivelRiesgo.MEDIO);
        assertThat(Analisis.consulta("URGENTE: tu cuenta fue bloqueada, haz click aquí", List.of()).nivel())
                .isEqualTo(NivelRiesgo.ALTO);
    }

    @Test
    void comprobanteUsaElMismoCriterio() {
        var alta = new Senal(Senal.Tipo.OPERACION_REPETIDA, "repetida");
        var media = new Senal(Senal.Tipo.COMPROBANTE_ANTIGUO, "antiguo");

        assertThat(Analisis.comprobante(EstadoComprobante.LEIDO, List.of(alta, media))).isEqualTo(NivelRiesgo.ALTO);
        assertThat(Analisis.comprobante(EstadoComprobante.LEIDO, List.of(media))).isEqualTo(NivelRiesgo.MEDIO);
        assertThat(Analisis.comprobante(EstadoComprobante.LEIDO, List.of())).isEqualTo(NivelRiesgo.BAJO);
        assertThat(Analisis.comprobante(EstadoComprobante.LECTURA_INSUFICIENTE, List.of()))
                .isEqualTo(NivelRiesgo.NO_CONCLUYENTE);
    }
}
