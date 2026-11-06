package pe.phishguard.acceso;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;
import pe.phishguard.config.TiempoConfig;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** HU-18: reglas de la gestión de usuarios del panel. */
@DataJpaTest
@Import({UsuariosService.class, AccesoService.class, AuditoriaService.class, TiempoConfig.class,
        UsuariosServiceTest.Encoder.class})
class UsuariosServiceTest {

    @TestConfiguration
    static class Encoder {
        @Bean
        PasswordEncoder passwordEncoder() {
            return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }
    }

    @Autowired
    private UsuariosService service;

    @Autowired
    private AccesoService accesoService;

    @Autowired
    private AdministradorRepository repository;

    @Autowired
    private AuditoriaService auditoria;

    @BeforeEach
    void iniciarSesion() {
        accesoService.crear("rosa", "Rosa Quispe", null, "Bodega-Central-2026", Rol.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("rosa", null, "ROLE_ADMIN"));
    }

    @AfterEach
    void cerrarSesion() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void creaElUsuarioConUnaContrasenaTemporalQueCumpleLaPolitica() {
        var creado = service.crear("  JPerez ", "Juan Pérez", "+51 987-654-321", Rol.AUDITOR);

        Administrador juan = repository.findByUsuario("jperez").orElseThrow();
        assertThat(creado.usuario()).isEqualTo("jperez");
        assertThat(creado.passwordTemporal()).hasSize(16);
        assertThat(PoliticaContrasena.incumplidos(creado.passwordTemporal(), "jperez")).isEmpty();
        assertThat(juan.getPasswordHash()).doesNotContain(creado.passwordTemporal()).startsWith("{bcrypt}");
        assertThat(juan.isDebeCambiarPassword()).isTrue();
        assertThat(juan.tieneTotp()).isFalse();
        assertThat(juan.getTelefono()).isEqualTo("51987654321");
        assertThat(auditoria.listar(CategoriaAuditoria.USUARIOS, 0).getContent()).singleElement()
                .satisfies(e -> {
                    assertThat(e.getAccion()).isEqualTo("USUARIO_CREADO");
                    assertThat(e.getUsuario()).isEqualTo("rosa");
                    assertThat(e.getObjetivo()).isEqualTo("jperez");
                    assertThat(e.getDetalle()).doesNotContain(creado.passwordTemporal());
                });
    }

    @Test
    void rechazaDatosInvalidosYUsuariosRepetidos() {
        assertThatThrownBy(() -> service.crear("rosa", "Otra Rosa", null, Rol.AUDITOR))
                .hasMessageContaining("Ya existe");
        assertThatThrownBy(() -> service.crear("a b", "Nombre", null, Rol.AUDITOR))
                .hasMessageContaining("3 a 40");
        assertThatThrownBy(() -> service.crear("ana", "", null, Rol.AUDITOR)).hasMessageContaining("nombre");
        assertThatThrownBy(() -> service.crear("ana", "Ana Torres", "12345", Rol.AUDITOR))
                .hasMessageContaining("celular peruano");
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void siempreQuedaUnAdministradorActivoYNadieSeModificaASiMismo() {
        Long rosa = repository.findByUsuario("rosa").orElseThrow().getId();
        assertThatThrownBy(() -> service.desactivar(rosa)).hasMessageContaining("No puedes");
        assertThatThrownBy(() -> service.cambiarRol(rosa, Rol.AUDITOR)).hasMessageContaining("No puedes");

        // Otro administrador no puede dejar al panel sin administradores
        service.crear("luis", "Luis Ramos", null, Rol.ADMIN);
        Long luis = repository.findByUsuario("luis").orElseThrow().getId();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("luis", null, "ROLE_ADMIN"));
        service.desactivar(rosa);
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("ana", null, "ROLE_ADMIN"));
        assertThatThrownBy(() -> service.desactivar(luis)).hasMessageContaining("al menos un administrador");
        assertThatThrownBy(() -> service.cambiarRol(luis, Rol.AUDITOR)).hasMessageContaining("al menos un administrador");

        service.reactivar(rosa);
        assertThat(service.cambiarRol(luis, Rol.AUDITOR).getRol()).isEqualTo(Rol.AUDITOR);
    }

    @Test
    void desactivarYCambiarElRolInvalidanLasSesionesAnteriores() {
        service.crear("ana", "Ana Torres", null, Rol.AUDITOR);
        Administrador ana = repository.findByUsuario("ana").orElseThrow();
        Instant antes = Instant.now().minusSeconds(60);
        Instant despues = Instant.now().plusSeconds(60);

        service.cambiarRol(ana.getId(), Rol.ADMIN);
        assertThat(ana.sesionVigente(antes)).isFalse();
        assertThat(ana.sesionVigente(despues)).isTrue();

        service.desactivar(ana.getId());
        assertThat(ana.sesionVigente(despues)).isFalse();
        assertThatThrownBy(() -> service.desactivar(ana.getId())).hasMessageContaining("ya estaba desactivado");
        assertThatThrownBy(() -> service.desbloquear(ana.getId())).hasMessageContaining("no está bloqueado");
    }

    @Test
    void normalizaElWhatsapp() {
        assertThat(UsuariosService.normalizarTelefono("987654321")).isEqualTo("51987654321");
        assertThat(UsuariosService.normalizarTelefono("+51 (987) 654-321")).isEqualTo("51987654321");
        assertThat(UsuariosService.normalizarTelefono(" ")).isNull();
        assertThatThrownBy(() -> UsuariosService.normalizarTelefono("51187654321"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
