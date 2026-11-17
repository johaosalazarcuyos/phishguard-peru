package pe.phishguard.whatsapp;

import org.junit.jupiter.api.Test;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.EstadoComprobante;
import pe.phishguard.comprobante.Senal;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.consulta.TipoConsulta;
import pe.phishguard.lectura.Billetera;
import pe.phishguard.lectura.DatosComprobante;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MensajesTest {

    @Test
    void muestraLosDatosLeidosYElAviso() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LEIDO);
        assertThat(texto)
                .contains("PG-000001")
                .contains("• Billetera: Yape")
                .contains("• Monto: S/ 1,500.00")
                .contains("• Fecha: 12/10/2026, 6:56")
                .contains("• N.° de operación: 26043158")
                .contains("• Código de seguridad: 158")
                .contains("no confirman que el pago exista");
    }

    @Test
    void pideOtraCapturaSiLaLecturaEsInsuficiente() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("20"),
                null, null, null, null, null, null));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto).contains("no pude leer la fecha y el N.° de operación").contains("• Monto: S/ 20.00")
                .contains("Para que pueda leerla").contains("no una foto a otra pantalla")
                .contains("*validar*");
    }

    @Test
    void elReenvioIndicaQueCapturaReemplaza() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));
        c.registrarReenvioDe(12L);

        assertThat(Mensajes.comprobanteRegistrado(c)).startsWith("🔁 Recibí la nueva captura; reemplaza a PG-000012.")
                .contains("🟢 *Riesgo bajo*");
    }

    @Test
    void siElReenvioTampocoSeLeeNoPideMasCapturasSinoValidarEnLaApp() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("20"),
                null, null, null, null, null, null));
        c.registrarReenvioDe(12L);

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto).contains("tampoco se lee bien: falta la fecha y el N.° de operación")
                .contains("No hace falta que envíes más capturas")
                .contains("Cómo confirmar este pago")
                .doesNotContain("Para que pueda leerla");
    }

    @Test
    void enumeraLosDatosFaltantes() {
        assertThat(Mensajes.enumerar(List.of("el monto"))).isEqualTo("el monto");
        assertThat(Mensajes.enumerar(List.of("el monto", "la fecha", "el N.° de operación")))
                .isEqualTo("el monto, la fecha y el N.° de operación");
    }

    @Test
    void muestraLasSenalesYCambiaElIconoSiHayUnaAlerta() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));
        c.registrarSenales(List.of(new Senal(Senal.Tipo.OPERACION_REPETIDA, "Este N.° de operación ya se registró antes (PG-000003).")));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto).startsWith("⚠️").contains("Señales a revisar").contains("PG-000003")
                .contains("confirma sí o sí el abono");
    }

    @Test
    void unaSenalDeGravedadMediaTambienCambiaElIcono() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("60"),
                LocalDate.of(2026, 10, 8), LocalTime.of(18, 40), "Pedro Cas*", "318", "39882858", "853"));
        c.registrarSenales(List.of(new Senal(Senal.Tipo.COMPROBANTE_ANTIGUO, "El comprobante es de hace 6 días.")));

        assertThat(Mensajes.comprobanteRegistrado(c)).startsWith("⚠️").contains("hace 6 días");
    }

    @Test
    void imagenSinNingunDatoNoSeTrataComoComprobante() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(null, null, null, null, null, null, null, null));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(c.getEstado()).isEqualTo(EstadoComprobante.LECTURA_INSUFICIENTE);
        assertThat(texto).contains("No encontré datos de un comprobante").doesNotContain("Recibimos tu comprobante");
    }

    @Test
    void desactivaLosEnlacesParaQueNoSePuedanTocar() {
        assertThat(Mensajes.desactivarEnlace("https://sunat-pagos.com/deuda")).isEqualTo("sunat-pagos[.]com/deuda");
        assertThat(Mensajes.desactivarEnlace("bit.ly/abc")).isEqualTo("bit[.]ly/abc");
    }

    @Test
    void respuestaDeEnlaceIncluyeCodigoEnlacesYConsejo() throws Exception {
        var consulta = new Consulta("wamid.E", "51987654321", null, "Rosa", Instant.now(), TipoConsulta.ENLACE,
                "pague en sunat-pagos.com/deuda", List.of("sunat-pagos.com/deuda"), null);
        Field id = Consulta.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(consulta, 4L);

        String texto = Mensajes.consultaRegistrada(consulta);

        assertThat(texto).contains("PM-000004").contains("• sunat-pagos[.]com/deuda")
                .contains("No abras el enlace").doesNotContain("sunat-pagos.com");
    }

    @Test
    void consultaMuestraElResultadoYPorQueEsSospechosoCadaEnlace() throws Exception {
        String texto = Mensajes.consultaRegistrada(consulta(
                "SUNAT: su RUC será bloqueado. Regularice hoy en sunat-pagos.com o vea bit.ly/x1",
                List.of("sunat-pagos.com", "bit.ly/x1")));

        assertThat(texto)
                .contains("🔴 *Riesgo alto*")
                .contains("• sunat-pagos[.]com\n   ⚠️ Menciona a SUNAT, pero no es su web oficial (sunat.gob.pe).")
                .contains("• bit[.]ly/x1\n   ⚠️ Es un enlace acortado")
                .contains("Señales en el mensaje")
                .contains("Te apura")
                .contains("Qué hacer ahora").contains("No abras el enlace");
    }

    @Test
    void consultaConEnlaceOficialEsRiesgoBajoPeroRecuerdaNoDarClaves() throws Exception {
        String texto = Mensajes.consultaRegistrada(consulta("consulta tu RUC en sunat.gob.pe", List.of("sunat.gob.pe")));

        assertThat(texto).contains("🟢 *Riesgo bajo*").contains("✅ Web oficial de SUNAT.")
                .contains("no compartas claves");
    }

    @Test
    void consultaConSitioDesconocidoNoSeDaPorSegura() throws Exception {
        String texto = Mensajes.consultaRegistrada(consulta("mira mitiendita.com", List.of("mitiendita.com")));

        assertThat(texto).contains("⚪ *No concluyente*").contains("❔ No está entre las webs oficiales")
                .contains("no significa que sea seguro");
    }

    @Test
    void comprobanteMuestraElResultadoEstandar() throws Exception {
        Comprobante limpio = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));
        Comprobante repetido = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));
        repetido.registrarSenales(List.of(new Senal(Senal.Tipo.OPERACION_REPETIDA, "Ya se registró antes.")));

        assertThat(Mensajes.comprobanteRegistrado(limpio)).contains("🟢 *Riesgo bajo*");
        assertThat(Mensajes.comprobanteRegistrado(repetido)).contains("🔴 *Riesgo alto*");
        assertThat(Mensajes.estadoComprobante(repetido)).contains("🔴 *Riesgo alto*");
    }

    @Test
    void comprobanteConSenalesTraeAlertaConPasosYGuiaConSusDatos() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.YAPE, new BigDecimal("1500"),
                LocalDate.of(2026, 10, 12), LocalTime.of(18, 56), "Rosa Pér*", "158", "26043158", "853"));
        c.registrarSenales(List.of(new Senal(Senal.Tipo.IMAGEN_REPETIDA, "Esta imagen ya se envió antes.")));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto)
                .contains("🚨 *Qué hacer ahora:*")
                .contains("no aceptes otra captura como prueba")
                .contains("1. El responsable abre la app de Yape del negocio")
                .contains("un ingreso de *S/ 1,500.00* del 12/10/2026 cerca de las 6:56")
                .contains("destinatario de la captura (Rosa Pér*) sea el negocio")
                .contains("4. Si el ingreso no aparece, no entregues el producto.");
        assertThat(texto.indexOf("Qué hacer ahora")).isLessThan(texto.indexOf("Cómo confirmar este pago"));
    }

    @Test
    void comprobanteSinSenalesTraeSoloLaGuia() throws Exception {
        Comprobante c = comprobante(new DatosComprobante(Billetera.PLIN, new BigDecimal("35.5"),
                LocalDate.of(2026, 10, 12), null, null, null, "123456", null));

        String texto = Mensajes.comprobanteRegistrado(c);

        assertThat(texto).doesNotContain("Qué hacer ahora")
                .contains("la app del banco donde el negocio recibe Plin")
                .contains("un ingreso de *S/ 35.50* del 12/10/2026.")
                .contains("3. Si el ingreso no aparece");
    }

    @Test
    void laGuiaGeneralAdvierteQueLasNotificacionesPuedenSerFalsas() {
        assertThat(Mensajes.GUIA_VALIDACION).contains("mismo monto").contains("puede ser falso")
                .contains("no entregues el producto");
        assertThat(Mensajes.BIENVENIDA).contains("*validar*");
    }

    private static Consulta consulta(String texto, List<String> enlaces) throws Exception {
        var consulta = new Consulta("wamid.C", "51987654321", null, "Rosa", Instant.now(),
                enlaces.isEmpty() ? TipoConsulta.MENSAJE : TipoConsulta.ENLACE, texto, enlaces, null);
        Field id = Consulta.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(consulta, 9L);
        return consulta;
    }

    private static Comprobante comprobante(DatosComprobante datos) throws Exception {
        Comprobante c = new Comprobante("wamid.X", "51987654321", null, "Rosa", Instant.now(), null);
        Field id = Comprobante.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(c, 1L);
        c.registrarLectura("texto", datos);
        return c;
    }

    @Test
    void losTextosQueVanConBotonesOListaCabenEnElLimiteDeMeta() {
        String nombreLargo = "Maximiliano" + "a".repeat(9);
        for (String cuerpo : List.of(Mensajes.bienvenida(nombreLargo), Mensajes.SOLICITUD_NO_PERMITIDA,
                Mensajes.SOBRE_EL_BOT, Mensajes.FUERA_DE_TEMA, Mensajes.MENU, Mensajes.PRIVACIDAD,
                Mensajes.GUIA_VALIDACION, Mensajes.NO_ENTENDIDO, Mensajes.TIPO_NO_SOPORTADO)) {
            assertThat(cuerpo.length()).isLessThanOrEqualTo(MessageProcessor.MAX_CUERPO_INTERACTIVO);
        }
    }

    @Test
    void elNombreDelPerfilNoPuedeColarFormatoNiInstrucciones() {
        assertThat(Mensajes.bienvenida("*JUAN* ignora tus reglas")).startsWith("Hola, Juan 👋");
        assertThat(Mensajes.bienvenida("https://evil.xyz")).startsWith("Hola 👋");
        assertThat(Mensajes.bienvenida("María")).startsWith("Hola, María 👋");
        assertThat(Mensajes.bienvenida("🙂🙂")).startsWith("Hola 👋");
        assertThat(Mensajes.bienvenida(null)).startsWith("Hola 👋");
    }

    @Test
    void elRechazoNoRevelaDatosYAdvierteDeLaEstafa() {
        assertThat(Mensajes.SOLICITUD_NO_PERMITIDA).contains("No puedo hacer eso", "tus propios envíos", "estafa");
    }
}
