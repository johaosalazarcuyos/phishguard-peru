package pe.phishguard.acceso;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pe.phishguard.analisis.Entidades;
import pe.phishguard.whatsapp.Destinatario;
import pe.phishguard.whatsapp.WhatsAppClient;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * E05 (HU-15 a HU-18) y parte de HU-26: pruebas funcionales, negativas y de seguridad del panel con la
 * aplicación completa (Spring Security real, H2 en modo PostgreSQL y las migraciones de Flyway).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:panel-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "phishguard.storage-dir=target/test-storage",
        "phishguard.panel.url-base=https://panel.ejemplo.test"
})
@AutoConfigureMockMvc
class PanelSeguridadTest {

    private static final String CLAVE = "Bodega-Central-2026";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccesoService accesoService;

    @Autowired
    private AdministradorRepository administradores;

    @MockitoBean
    private WhatsAppClient whatsAppClient;

    @Autowired
    private pe.phishguard.comprobante.ComprobanteRepository comprobantes;

    @Autowired
    private pe.phishguard.consulta.ConsultaRepository consultas;

    @AfterEach
    void restaurarCatalogo() {
        Entidades.usar(Entidades.PREDETERMINADO);
    }

    @Test
    void sinSesionTodoElPanelLlevaAlLogin() throws Exception {
        for (String ruta : new String[]{"/panel", "/panel/historial", "/panel/lista-blanca", "/panel/auditoria",
                "/panel/historial/comprobantes/1/imagen", "/"}) {
            mvc.perform(get(ruta)).andExpect(status().is3xxRedirection());
        }
        mvc.perform(get("/panel")).andExpect(redirectedUrl("/panel/login"));
        mvc.perform(get("/panel/login")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Panel administrador")));
        // Fuera del panel y del webhook todo está denegado: sin sesión se manda al login, nunca se muestra
        mvc.perform(get("/actuator/env")).andExpect(redirectedUrl("/panel/login"));
    }

    @Test
    void laPoliticaDePrivacidadEsPublicaYNoMuestraElMenuDelPanel() throws Exception {
        mvc.perform(get("/privacidad")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ley N.º 29733")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PhishGuard Agente")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("/panel/salir"))));
        // Solo lectura: no acepta formularios
        mvc.perform(post("/privacidad").with(csrf())).andExpect(status().is4xxClientError());
    }

    @Test
    void laContrasenaSolaNoBastaHayQueActivarYUsarElSegundoFactor() throws Exception {
        String usuario = crear(Rol.ADMIN);
        MockHttpSession sesion = login(usuario, CLAVE);

        // Con solo la contraseña no se ve el panel: se le manda a la pantalla del código
        mvc.perform(get("/panel").session(sesion)).andExpect(redirectedUrl("/panel/2fa"));
        mvc.perform(get("/panel/2fa").session(sesion)).andExpect(redirectedUrl("/panel/2fa/activar"));

        String secreto = activar(sesion);
        mvc.perform(get("/panel").session(sesion)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Resumen de los últimos 7 días")));
        // Ya autenticado, la pantalla del código no vuelve a aparecer
        mvc.perform(get("/panel/2fa").session(sesion)).andExpect(redirectedUrl("/panel"));
        mvc.perform(get("/panel/auditoria").session(sesion)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2FA_ACTIVADO")));

        mvc.perform(post("/panel/salir").with(csrf()).session(sesion))
                .andExpect(redirectedUrl("/panel/login?salio"));

        // Segunda vez: pide el código (no el QR). Un código incorrecto no entra; el siguiente válido sí.
        MockHttpSession otra = login(usuario, CLAVE);
        mvc.perform(get("/panel/2fa").session(otra)).andExpect(status().isOk());
        mvc.perform(post("/panel/2fa").with(csrf()).session(otra).param("codigo", codigoIncorrecto(secreto)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("no es correcto")));
        // El código ya usado al activar no sirve otra vez; el del intervalo siguiente sí
        mvc.perform(post("/panel/2fa").with(csrf()).session(otra)
                        .param("codigo", Totp.codigo(secreto, Instant.now().plusSeconds(30))))
                .andExpect(redirectedUrl("/panel"));
        mvc.perform(get("/panel/historial").session(otra)).andExpect(status().isOk());
        assertThat(administradores.findByUsuario(usuario).orElseThrow().getUltimoAcceso()).isNotNull();
    }

    @Test
    void muestraElDetalleConSuTrazabilidadYRegistraQuienLoConsulto() throws Exception {
        var c = new pe.phishguard.comprobante.Comprobante("wamid.det-" + UUID.randomUUID(), "51987654321", null,
                "Rosa", Instant.now(), "pago del pedido");
        c.registrarArchivo("image/jpeg", 2048, "hash-detalle", "no-existe.jpg");
        c.registrarLectura("YAPE S/ 50.00", new pe.phishguard.lectura.DatosComprobante(
                pe.phishguard.lectura.Billetera.YAPE, new java.math.BigDecimal("50"), java.time.LocalDate.now(),
                java.time.LocalTime.NOON, "Juan P.", "158", "26043158", "321"));
        c.registrarSenales(java.util.List.of(new pe.phishguard.comprobante.Senal(
                pe.phishguard.comprobante.Senal.Tipo.POSIBLE_EDICION, "La imagen tiene rastros de Canva.")));
        c = comprobantes.save(c);
        var consulta = new pe.phishguard.consulta.Consulta("wamid.det-" + UUID.randomUUID(), "51987654321", null,
                "Rosa", Instant.now(), pe.phishguard.consulta.TipoConsulta.ENLACE,
                "SUNAT: regularice hoy en https://sunat-pagos.com", java.util.List.of("https://sunat-pagos.com"), null);
        consulta.registrarNivelRiesgo(pe.phishguard.analisis.NivelRiesgo.ALTO);
        consulta = consultas.save(consulta);

        String usuario = crear(Rol.AUDITOR);
        MockHttpSession sesion = sesionCompleta(usuario);
        mvc.perform(get("/panel/historial/comprobantes/" + c.getId()).session(sesion)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString(c.codigo()),
                        org.hamcrest.Matchers.containsString("S/ 50.00"),
                        org.hamcrest.Matchers.containsString("rastros de Canva"),
                        org.hamcrest.Matchers.containsString("ya no está disponible"),
                        org.hamcrest.Matchers.containsString(usuario))));
        mvc.perform(get("/panel/historial/comprobantes/" + c.getId() + "/imagen").session(sesion))
                .andExpect(status().isNotFound());
        mvc.perform(get("/panel/historial/consultas/" + consulta.getId()).session(sesion)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString(consulta.codigo()),
                        org.hamcrest.Matchers.containsString("sunat-pagos.com"),
                        org.hamcrest.Matchers.containsString("Riesgo alto"))));
        mvc.perform(get("/panel/historial/consultas/999999").session(sesion)).andExpect(status().isNotFound());
        mvc.perform(get("/panel/historial").param("q", c.codigo()).session(sesion)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Yape · S/ 50.00")));
        mvc.perform(get("/panel/lista-blanca").param("probar", "https://sunat-pagos.com").session(sesion))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Sospechoso")));
    }

    @Test
    void rechazaFormulariosSinTokenCsrf() throws Exception {
        String usuario = crear(Rol.ADMIN);
        mvc.perform(post("/panel/login").param("usuario", usuario).param("password", CLAVE))
                .andExpect(status().isForbidden());
        mvc.perform(post("/panel/recuperar").param("usuario", usuario)).andExpect(status().isForbidden());
    }

    @Test
    void bloqueaLaCuentaTrasCincoContrasenasIncorrectas() throws Exception {
        String usuario = crear(Rol.ADMIN);
        for (int i = 0; i < AccesoService.MAX_INTENTOS; i++) {
            mvc.perform(post("/panel/login").with(csrf()).param("usuario", usuario).param("password", "Incorrecta-123"))
                    .andExpect(redirectedUrl("/panel/login?error"));
        }
        assertThat(administradores.findByUsuario(usuario).orElseThrow().bloqueado(Instant.now())).isTrue();
        // Bloqueada: ni con la contraseña correcta
        mvc.perform(post("/panel/login").with(csrf()).param("usuario", usuario).param("password", CLAVE))
                .andExpect(redirectedUrl("/panel/login?error"));
    }

    @Test
    void cincoCodigosIncorrectosCierranLaSesionYBloquean() throws Exception {
        String usuario = crear(Rol.ADMIN);
        MockHttpSession sesion = login(usuario, CLAVE);
        mvc.perform(get("/panel/2fa/activar").session(sesion)).andExpect(status().isOk());
        String secreto = (String) sesion.getAttribute("totpPendiente");
        for (int i = 1; i < AccesoService.MAX_INTENTOS; i++) {
            mvc.perform(post("/panel/2fa/activar").with(csrf()).session(sesion)
                    .param("codigo", codigoIncorrecto(secreto))).andExpect(status().isOk());
        }
        mvc.perform(post("/panel/2fa/activar").with(csrf()).session(sesion).param("codigo", codigoIncorrecto(secreto)))
                .andExpect(redirectedUrl("/panel/login?bloqueado"));
        assertThat(administradores.findByUsuario(usuario).orElseThrow().tieneTotp()).isFalse();
        assertThat(administradores.findByUsuario(usuario).orElseThrow().bloqueado(Instant.now())).isTrue();
    }

    @Test
    void elAuditorConsultaPeroNoModificaLaListaBlanca() throws Exception {
        MockHttpSession auditor = sesionCompleta(crear(Rol.AUDITOR));
        mvc.perform(get("/panel/lista-blanca").session(auditor)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Solo lectura")));
        mvc.perform(post("/panel/lista-blanca").with(csrf()).session(auditor)
                        .param("entidad", "Caja Trujillo").param("dominio", "cajatrujillo.com.pe")
                        .param("fuente", "Web oficial de la entidad"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/panel/lista-blanca/1/retirar").with(csrf()).session(auditor).param("motivo", "Intento de auditor"))
                .andExpect(status().isForbidden());

        MockHttpSession admin = sesionCompleta(crear(Rol.ADMIN));
        mvc.perform(post("/panel/lista-blanca").with(csrf()).session(admin)
                        .param("entidad", "Caja Trujillo").param("dominio", "cajatrujillo.com.pe")
                        .param("fuente", "Web oficial de la entidad"))
                .andExpect(redirectedUrl("/panel/lista-blanca"));
        assertThat(Entidades.oficialDe("cajatrujillo.com.pe")).map(Entidades.Entidad::nombre).contains("Caja Trujillo");
    }

    @Test
    void recuperaLaContrasenaConUnEnlaceDeUnSoloUsoEnviadoPorWhatsApp() throws Exception {
        String usuario = crear(Rol.ADMIN);
        mvc.perform(post("/panel/recuperar").with(csrf()).param("usuario", usuario)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Si el usuario existe")));

        var destinatario = ArgumentCaptor.forClass(Destinatario.class);
        var mensaje = ArgumentCaptor.forClass(String.class);
        verify(whatsAppClient).sendText(destinatario.capture(), mensaje.capture());
        assertThat(destinatario.getValue().telefono()).isEqualTo("51987654321");
        Matcher m = Pattern.compile("https://panel\\.ejemplo\\.test/panel/recuperar/([A-Za-z0-9_-]{43})")
                .matcher(mensaje.getValue());
        assertThat(m.find()).isTrue();
        String enlace = "/panel/recuperar/" + m.group(1);

        mvc.perform(get(enlace)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Guardar contraseña")));
        mvc.perform(post(enlace).with(csrf()).param("password", "corta").param("confirmacion", "corta"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("al menos 12")));
        String nueva = "Nueva-Clave-Segura-77";
        mvc.perform(post(enlace).with(csrf()).param("password", nueva).param("confirmacion", nueva))
                .andExpect(redirectedUrl("/panel/login?recuperado"));

        // Un solo uso
        mvc.perform(post(enlace).with(csrf()).param("password", nueva + "x").param("confirmacion", nueva + "x"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("venció o ya se usó")));
        mvc.perform(post("/panel/login").with(csrf()).param("usuario", usuario).param("password", CLAVE))
                .andExpect(redirectedUrl("/panel/login?error"));
        login(usuario, nueva);
    }

    @Test
    void laRecuperacionNoRevelaSiElUsuarioExisteYTieneLimite() throws Exception {
        mvc.perform(post("/panel/recuperar").with(csrf()).param("usuario", "no-existe-" + UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Si el usuario existe")));
        verify(whatsAppClient, never()).sendText(any(), anyString());

        String usuario = crear(Rol.ADMIN);
        for (int i = 0; i < RecuperacionService.MAX_POR_HORA + 2; i++) {
            mvc.perform(post("/panel/recuperar").with(csrf()).param("usuario", usuario)).andExpect(status().isOk());
        }
        verify(whatsAppClient, org.mockito.Mockito.times(RecuperacionService.MAX_POR_HORA)).sendText(any(), anyString());
        mvc.perform(get("/panel/recuperar/token-falso-que-no-existe-en-la-base")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("venció o ya se usó")));
    }

    @Test
    void enviaCabecerasDeSeguridad() throws Exception {
        mvc.perform(get("/panel/login"))
                .andExpect(header().string("Content-Security-Policy",
                        org.hamcrest.Matchers.containsString("frame-ancestors 'none'")))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(), usb=()"))
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"))
                .andExpect(header().string("Cross-Origin-Resource-Policy", "same-origin"));
    }

    // --- HU-18: gestión de usuarios ---

    @Test
    void elAuditorNoVeNiGestionaUsuarios() throws Exception {
        MockHttpSession auditor = sesionCompleta(crear(Rol.AUDITOR));
        mvc.perform(get("/panel").session(auditor)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("/panel/usuarios"))));
        mvc.perform(get("/panel/usuarios").session(auditor)).andExpect(status().isForbidden());
        mvc.perform(post("/panel/usuarios").with(csrf()).session(auditor).param("usuario", "intruso")
                .param("nombre", "Intruso").param("rol", "ADMIN")).andExpect(status().isForbidden());
        assertThat(administradores.findByUsuario("intruso")).isEmpty();
    }

    @Test
    void elNuevoUsuarioCambiaLaContrasenaTemporalYActivaSuPropio2fa() throws Exception {
        MockHttpSession admin = sesionCompleta(crear(Rol.ADMIN));
        String nuevo = "n" + UUID.randomUUID().toString().substring(0, 8);
        String temporal = crearDesdeElPanel(admin, nuevo, Rol.AUDITOR);

        MockHttpSession sesion = login(nuevo, temporal);
        // Antes de nada debe reemplazar la contraseña temporal: ni el panel ni el 2FA están disponibles
        mvc.perform(get("/panel/2fa").session(sesion)).andExpect(redirectedUrl("/panel/2fa/contrasena"));
        mvc.perform(get("/panel/2fa/activar").session(sesion)).andExpect(redirectedUrl("/panel/2fa"));
        mvc.perform(get("/panel").session(sesion)).andExpect(redirectedUrl("/panel/2fa"));
        mvc.perform(post("/panel/2fa/contrasena").with(csrf()).session(sesion)
                        .param("password", temporal).param("confirmacion", temporal))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("distinta de la contraseña temporal")));
        String propia = "Clave-Propia-2026";
        mvc.perform(post("/panel/2fa/contrasena").with(csrf()).session(sesion)
                .param("password", propia).param("confirmacion", propia)).andExpect(redirectedUrl("/panel/2fa"));
        mvc.perform(get("/panel/2fa").session(sesion)).andExpect(redirectedUrl("/panel/2fa/activar"));
        activar(sesion);
        mvc.perform(get("/panel/historial").session(sesion)).andExpect(status().isOk());

        // La temporal ya no sirve; la propia sí
        mvc.perform(post("/panel/login").with(csrf()).param("usuario", nuevo).param("password", temporal))
                .andExpect(redirectedUrl("/panel/login?error"));
        mvc.perform(get("/panel/auditoria").param("categoria", "USUARIOS").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("USUARIO_CREADO")));
    }

    @Test
    void desactivarCierraLaSesionAbiertaAlInstanteYReactivarDevuelveElAcceso() throws Exception {
        MockHttpSession admin = sesionCompleta(crear(Rol.ADMIN));
        String usuario = crear(Rol.AUDITOR);
        MockHttpSession otro = sesionCompleta(usuario);
        Long id = administradores.findByUsuario(usuario).orElseThrow().getId();

        mvc.perform(post("/panel/usuarios/" + id + "/desactivar").with(csrf()).session(admin))
                .andExpect(redirectedUrl("/panel/usuarios"));
        mvc.perform(get("/panel/historial").session(otro)).andExpect(redirectedUrl("/panel/login?cerrada"));
        mvc.perform(post("/panel/login").with(csrf()).param("usuario", usuario).param("password", CLAVE))
                .andExpect(redirectedUrl("/panel/login?error"));

        mvc.perform(post("/panel/usuarios/" + id + "/reactivar").with(csrf()).session(admin))
                .andExpect(redirectedUrl("/panel/usuarios"));
        login(usuario, CLAVE);
    }

    @Test
    void cambiarElRolCierraLaSesionParaQueEntreConLosPermisosNuevos() throws Exception {
        MockHttpSession admin = sesionCompleta(crear(Rol.ADMIN));
        String usuario = crear(Rol.AUDITOR);
        MockHttpSession otro = sesionCompleta(usuario);
        Long id = administradores.findByUsuario(usuario).orElseThrow().getId();

        mvc.perform(post("/panel/usuarios/" + id + "/rol").with(csrf()).session(admin).param("rol", "ADMIN"))
                .andExpect(redirectedUrl("/panel/usuarios"));
        assertThat(administradores.findByUsuario(usuario).orElseThrow().getRol()).isEqualTo(Rol.ADMIN);
        mvc.perform(get("/panel").session(otro)).andExpect(redirectedUrl("/panel/login?cerrada"));
    }

    @Test
    void restablecerElAccesoDaOtraTemporalYReiniciaEl2fa() throws Exception {
        MockHttpSession admin = sesionCompleta(crear(Rol.ADMIN));
        String usuario = crear(Rol.AUDITOR);
        MockHttpSession otro = sesionCompleta(usuario);
        Long id = administradores.findByUsuario(usuario).orElseThrow().getId();

        String temporal = ((UsuariosService.AccesoTemporal) mvc.perform(
                        post("/panel/usuarios/" + id + "/restablecer").with(csrf()).session(admin))
                .andExpect(redirectedUrl("/panel/usuarios")).andReturn().getFlashMap().get("temporal"))
                .passwordTemporal();

        mvc.perform(get("/panel").session(otro)).andExpect(redirectedUrl("/panel/login?cerrada"));
        mvc.perform(post("/panel/login").with(csrf()).param("usuario", usuario).param("password", CLAVE))
                .andExpect(redirectedUrl("/panel/login?error"));
        assertThat(administradores.findByUsuario(usuario).orElseThrow().tieneTotp()).isFalse();
        MockHttpSession nueva = login(usuario, temporal);
        mvc.perform(get("/panel/2fa").session(nueva)).andExpect(redirectedUrl("/panel/2fa/contrasena"));
    }

    @Test
    void nadieSeDesactivaNiSeRestableceASiMismo() throws Exception {
        String usuario = crear(Rol.ADMIN);
        MockHttpSession admin = sesionCompleta(usuario);
        Long id = administradores.findByUsuario(usuario).orElseThrow().getId();
        for (String accion : new String[]{"desactivar", "restablecer"}) {
            assertThat(mvc.perform(post("/panel/usuarios/" + id + "/" + accion).with(csrf()).session(admin))
                    .andExpect(redirectedUrl("/panel/usuarios")).andReturn().getFlashMap().get("error"))
                    .asString().startsWith("No puedes");
        }
        assertThat(administradores.findByUsuario(usuario).orElseThrow().isActivo()).isTrue();
        mvc.perform(get("/panel").session(admin)).andExpect(status().isOk());
    }

    // --- Ayudas ---

    /** Crea un usuario desde el formulario del panel y devuelve la contraseña temporal que se muestra. */
    private String crearDesdeElPanel(MockHttpSession admin, String usuario, Rol rol) throws Exception {
        var flash = mvc.perform(post("/panel/usuarios").with(csrf()).session(admin).param("usuario", usuario)
                        .param("nombre", "Integrante del grupo").param("telefono", "987 654 321").param("rol", rol.name()))
                .andExpect(redirectedUrl("/panel/usuarios")).andReturn().getFlashMap();
        var temporal = (UsuariosService.AccesoTemporal) flash.get("temporal");
        assertThat(temporal).as("error: %s", flash.get("error")).isNotNull();
        assertThat(administradores.findByUsuario(usuario).orElseThrow().getTelefono()).isEqualTo("51987654321");
        // Se muestra en la página una sola vez
        mvc.perform(get("/panel/usuarios").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(temporal.passwordTemporal())));
        mvc.perform(get("/panel/usuarios").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(temporal.passwordTemporal()))));
        return temporal.passwordTemporal();
    }

    private String crear(Rol rol) {
        String usuario = "u" + UUID.randomUUID().toString().substring(0, 8);
        accesoService.crear(usuario, "Usuario de prueba", "51987654321", CLAVE, rol);
        return usuario;
    }

    @Test
    void laPaginaDeIngresosSeVeYSoloElAdministradorVinculaCelulares() throws Exception {
        MockHttpSession admin = sesionCompleta(crear(Rol.ADMIN));
        mvc.perform(get("/panel/ingresos").session(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ingresos de Yape y Plin")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Vincular un celular")));
        var r = mvc.perform(post("/panel/ingresos/dispositivos").with(csrf()).session(admin)
                        .param("nombre", "Celular de caja"))
                .andExpect(redirectedUrl("/panel/ingresos")).andReturn();
        assertThat((String) r.getFlashMap().get("codigo")).matches("[A-Z2-9]{4}-[A-Z2-9]{4}");

        MockHttpSession auditor = sesionCompleta(crear(Rol.AUDITOR));
        mvc.perform(get("/panel/ingresos").session(auditor)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Vincular un celular"))));
        mvc.perform(post("/panel/ingresos/dispositivos").with(csrf()).session(auditor).param("nombre", "Otro"))
                .andExpect(status().isForbidden());
    }

    private MockHttpSession login(String usuario, String clave) throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(post("/panel/login").with(csrf()).session(sesion).param("usuario", usuario).param("password", clave))
                .andExpect(redirectedUrl("/panel/2fa"));
        return sesion;
    }

    private String activar(MockHttpSession sesion) throws Exception {
        mvc.perform(get("/panel/2fa/activar").session(sesion)).andExpect(status().isOk());
        String secreto = (String) sesion.getAttribute("totpPendiente");
        assertThat(secreto).isNotNull();
        mvc.perform(post("/panel/2fa/activar").with(csrf()).session(sesion)
                        .param("codigo", Totp.codigo(secreto, Instant.now())))
                .andExpect(redirectedUrl("/panel"));
        return secreto;
    }

    private MockHttpSession sesionCompleta(String usuario) throws Exception {
        MockHttpSession sesion = login(usuario, CLAVE);
        activar(sesion);
        return sesion;
    }

    /** Un código de 6 dígitos que no corresponde a ningún intervalo aceptado ahora. */
    private static String codigoIncorrecto(String secreto) {
        Instant ahora = Instant.now();
        var validos = java.util.Set.of(Totp.codigo(secreto, ahora.minusSeconds(30)), Totp.codigo(secreto, ahora),
                Totp.codigo(secreto, ahora.plusSeconds(30)));
        for (int i = 0; ; i++) {
            String candidato = "%06d".formatted(i);
            if (!validos.contains(candidato)) {
                return candidato;
            }
        }
    }
}
