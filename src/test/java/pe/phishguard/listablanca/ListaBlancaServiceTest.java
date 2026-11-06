package pe.phishguard.listablanca;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.phishguard.analisis.AnalizadorEnlaces;
import pe.phishguard.analisis.EnlaceAnalizado.Clasificacion;
import pe.phishguard.analisis.Entidades;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;
import pe.phishguard.config.TiempoConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** E07 · HU-22 a HU-25, con la base real y el catálogo inicial que carga la migración V2. */
@DataJpaTest
@Import({ListaBlancaService.class, AuditoriaService.class, TiempoConfig.class})
class ListaBlancaServiceTest {

    @Autowired
    private ListaBlancaService service;

    @Autowired
    private DominioOficialRepository repository;

    @Autowired
    private AuditoriaService auditoria;

    @BeforeEach
    void iniciarSesion() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("rosa", null, "ROLE_ADMIN"));
        service.cargar();
    }

    @AfterEach
    void restaurar() {
        SecurityContextHolder.clearContext();
        Entidades.usar(Entidades.PREDETERMINADO);
    }

    @Test
    void cargaElCatalogoInicialDesdeLaBase() {
        assertThat(service.listar(null, ListaBlancaService.Estado.ACTIVOS)).hasSize(12);
        assertThat(service.listar("bcp", ListaBlancaService.Estado.ACTIVOS))
                .extracting(DominioOficial::getDominio).containsExactly("viabcp.com");
        assertThat(Entidades.catalogo()).extracting(Entidades.Entidad::nombre).contains("SUNAT", "BCP", "Yape");
        assertThat(Entidades.oficialDe("renta.sunat.gob.pe")).map(Entidades.Entidad::nombre).contains("SUNAT");
        // Un dominio del Estado que no es de una entidad del catálogo sigue siendo "el Estado peruano"
        assertThat(Entidades.oficialDe("midis.gob.pe")).contains(Entidades.ESTADO);
    }

    @Test
    void registraUnaEntidadNuevaYElAnalisisLaReconoceAlInstante() {
        assertThat(AnalizadorEnlaces.analizar("https://www.cajaarequipa.pe/login").clasificacion())
                .isEqualTo(Clasificacion.NO_VERIFICABLE);

        DominioOficial nuevo = service.registrar("Caja Arequipa", "https://WWW.CajaArequipa.pe/login?x=1", "",
                "Enlace desde la web de la SBS, revisado el 06/11");

        assertThat(nuevo.getDominio()).isEqualTo("cajaarequipa.pe");
        assertThat(nuevo.getPalabrasClave()).isEqualTo("cajaarequipa");
        assertThat(nuevo.getRegistradoPor()).isEqualTo("rosa");
        var analisis = AnalizadorEnlaces.analizar("https://www.cajaarequipa.pe/login");
        assertThat(analisis.clasificacion()).isEqualTo(Clasificacion.OFICIAL);
        assertThat(analisis.entidad()).isEqualTo("Caja Arequipa");
        // Y desde ya detecta imitaciones de la nueva entidad
        assertThat(AnalizadorEnlaces.analizar("https://cajaarequipa-pagos.com").clasificacion())
                .isEqualTo(Clasificacion.SOSPECHOSO);
    }

    @Test
    void agregaUnSegundoDominioAUnaEntidadExistente() {
        service.registrar("bcp", "bcp.com.pe", null, "Redirige a viabcp.com; confirmado en la web del BCP");

        assertThat(Entidades.oficialDe("www.bcp.com.pe")).map(Entidades.Entidad::nombre).contains("BCP");
        // Usa el nombre ya registrado y conserva sus palabras clave
        assertThat(service.listar("bcp.com.pe", ListaBlancaService.Estado.ACTIVOS))
                .singleElement().satisfies(d -> {
                    assertThat(d.getEntidad()).isEqualTo("BCP");
                    assertThat(d.getPalabrasClave()).isEqualTo("viabcp,bcp");
                });
    }

    @Test
    void rechazaDominiosInvalidosRepetidosDeOtraEntidadOImitaciones() {
        assertThatThrownBy(() -> service.registrar("BCP", "viabcp.com", null, "Fuente suficientemente larga"))
                .hasMessageContaining("ya está registrado");
        assertThatThrownBy(() -> service.registrar("Interbank", "viabcp.com", null, "Fuente suficientemente larga"))
                .hasMessageContaining("ya figura como dominio oficial de BCP");
        assertThatThrownBy(() -> service.registrar("Interbank", "bcp-pagos.com", null, "Fuente suficientemente larga"))
                .hasMessageContaining("parece imitar a BCP");
        assertThatThrownBy(() -> service.registrar("Caja", "192.168.1.10", null, "Fuente suficientemente larga"))
                .hasMessageContaining("no es un dominio válido");
        assertThatThrownBy(() -> service.registrar("Caja", "com.pe", null, "Fuente suficientemente larga"))
                .hasMessageContaining("terminación genérica");
        assertThatThrownBy(() -> service.registrar("Caja", "xn--bcp-pago.com", null, "Fuente suficientemente larga"))
                .hasMessageContaining("caracteres especiales");
        assertThatThrownBy(() -> service.registrar("Caja Piura", "cajapiura.pe", null, "web"))
                .hasMessageContaining("cómo verificaste");
        assertThat(repository.count()).isEqualTo(12);
    }

    @Test
    void retirarDesactivaSinBorrarYDejaRastroEnLaAuditoria() {
        DominioOficial plin = service.listar("plin.pe", ListaBlancaService.Estado.ACTIVOS).getFirst();

        service.retirar(plin.getId(), "Prueba: la entidad confirmó otro dominio");

        DominioOficial retirado = repository.findById(plin.getId()).orElseThrow();
        assertThat(retirado.isActivo()).isFalse();
        assertThat(retirado.getRetiradoPor()).isEqualTo("rosa");
        assertThat(retirado.getMotivoRetiro()).contains("otro dominio");
        assertThat(repository.count()).isEqualTo(12);
        assertThat(service.listar(null, ListaBlancaService.Estado.RETIRADOS)).extracting(DominioOficial::getDominio)
                .containsExactly("plin.pe");
        assertThat(AnalizadorEnlaces.analizar("https://plin.pe").clasificacion()).isNotEqualTo(Clasificacion.OFICIAL);
        assertThatThrownBy(() -> service.retirar(plin.getId(), "Otra vez el mismo dominio"))
                .hasMessageContaining("ya estaba retirado");
        assertThatThrownBy(() -> service.retirar(plin.getId(), "corto")).hasMessageContaining("por qué");

        assertThat(auditoria.listar(CategoriaAuditoria.LISTA_BLANCA, 0).getContent())
                .singleElement().satisfies(e -> {
                    assertThat(e.getAccion()).isEqualTo("DOMINIO_RETIRADO");
                    assertThat(e.getObjetivo()).isEqualTo("plin.pe");
                    assertThat(e.getUsuario()).isEqualTo("rosa");
                });
    }
}
