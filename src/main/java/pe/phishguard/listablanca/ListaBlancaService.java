package pe.phishguard.listablanca;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.phishguard.analisis.Entidades;
import pe.phishguard.analisis.Entidades.Entidad;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * E07: lista blanca de dominios oficiales que usa el análisis de enlaces (HU-09). Cada alta y cada retiro
 * queda en la auditoría (HU-25) y se aplica al análisis en el momento, sin reiniciar el servicio.
 */
@Service
public class ListaBlancaService {

    private static final Logger log = LoggerFactory.getLogger(ListaBlancaService.class);
    private static final Pattern DOMINIO =
            Pattern.compile("^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,24}$");
    /** Terminaciones que comparten miles de sitios: registrarlas volvería "oficial" cualquier dominio. */
    private static final Set<String> GENERICOS = Set.of("com.pe", "org.pe", "net.pe", "edu.pe", "nom.pe",
            "mil.pe", "com", "net", "org", "pe");
    private static final int MINIMO_FUENTE = 10;
    private static final int MINIMO_MOTIVO = 10;

    private final DominioOficialRepository repository;
    private final AuditoriaService auditoria;
    private final Clock clock;

    public ListaBlancaService(DominioOficialRepository repository, AuditoriaService auditoria, Clock clock) {
        this.repository = repository;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    /** Aplica al análisis los dominios activos. Si la tabla está vacía se mantiene el catálogo predeterminado. */
    @PostConstruct
    @Transactional(readOnly = true)
    public void cargar() {
        if (repository.count() == 0) {
            log.warn("La lista blanca está vacía: se usa el catálogo predeterminado.");
            return;
        }
        Entidades.usar(agrupar(repository.findByActivoTrueOrderByIdAsc()));
    }

    /** Agrupa por entidad respetando el orden de alta: el primer dominio registrado es el principal. */
    static List<Entidad> agrupar(List<DominioOficial> activos) {
        Map<String, List<String>> dominios = new LinkedHashMap<>();
        Map<String, Set<String>> claves = new LinkedHashMap<>();
        Map<String, String> nombres = new LinkedHashMap<>();
        for (DominioOficial d : activos) {
            String llave = d.getEntidad().toLowerCase(Locale.ROOT);
            nombres.putIfAbsent(llave, d.getEntidad());
            dominios.computeIfAbsent(llave, k -> new ArrayList<>()).add(d.getDominio());
            claves.computeIfAbsent(llave, k -> new LinkedHashSet<>()).addAll(d.listaPalabrasClave());
        }
        return nombres.entrySet().stream()
                .map(e -> new Entidad(e.getValue(), List.copyOf(dominios.get(e.getKey())),
                        List.copyOf(claves.get(e.getKey()))))
                .toList();
    }

    public enum Estado { ACTIVOS, RETIRADOS, TODOS }

    /** HU-22: consulta de dominios, con búsqueda por entidad o dominio. */
    @Transactional(readOnly = true)
    public List<DominioOficial> listar(String texto, Estado estado) {
        String buscado = Entidades.normalizar(texto == null ? "" : texto.trim());
        return repository.findAllByOrderByActivoDescEntidadAscIdAsc().stream()
                .filter(d -> switch (estado == null ? Estado.ACTIVOS : estado) {
                    case ACTIVOS -> d.isActivo();
                    case RETIRADOS -> !d.isActivo();
                    case TODOS -> true;
                })
                .filter(d -> buscado.isEmpty() || Entidades.normalizar(d.getEntidad()).contains(buscado)
                        || d.getDominio().contains(buscado))
                .toList();
    }

    /** Nombres de las entidades con algún dominio activo, para elegir al registrar uno nuevo. */
    @Transactional(readOnly = true)
    public List<String> entidades() {
        return repository.findByActivoTrueOrderByIdAsc().stream().map(DominioOficial::getEntidad).distinct().toList();
    }

    /**
     * HU-23: registra un dominio verificado. Rechaza dominios mal escritos, genéricos, ya registrados,
     * oficiales de otra entidad o que parecen imitar a otra entidad.
     *
     * @throws IllegalArgumentException con el motivo, para mostrarlo en el panel
     */
    @Transactional
    public DominioOficial registrar(String entidad, String dominio, String palabrasClave, String fuente) {
        String nombre = nombreEntidad(entidad);
        String host = normalizarDominio(dominio);
        String evidencia = fuente == null ? "" : fuente.trim();
        if (evidencia.length() < MINIMO_FUENTE) {
            throw new IllegalArgumentException(
                    "Indica cómo verificaste el dominio (p. ej., la página oficial de la entidad o la SBS).");
        }
        Optional<DominioOficial> existente = repository.findByActivoTrueOrderByIdAsc().stream()
                .filter(d -> d.getEntidad().equalsIgnoreCase(nombre)).findFirst();
        String nombreFinal = existente.map(DominioOficial::getEntidad).orElse(nombre);
        if (repository.findByDominioAndActivoTrue(host).stream()
                .anyMatch(d -> d.getEntidad().equalsIgnoreCase(nombreFinal))) {
            throw new IllegalArgumentException("%s ya está registrado para %s.".formatted(host, nombreFinal));
        }
        Entidades.oficialDe(host)
                .filter(e -> e != Entidades.ESTADO && !e.nombre().equalsIgnoreCase(nombreFinal))
                .ifPresent(e -> {
                    throw new IllegalArgumentException("%s ya figura como dominio oficial de %s."
                            .formatted(host, e.nombre()));
                });
        Entidades.imitadaEn(host)
                .filter(c -> !c.entidad().nombre().equalsIgnoreCase(nombreFinal))
                .ifPresent(c -> {
                    throw new IllegalArgumentException(("%s parece imitar a %s. Si de verdad es oficial de %s, "
                            + "confírmalo con la entidad antes de registrarlo.").formatted(host,
                            c.entidad().nombre(), nombreFinal));
                });

        List<String> claves = palabrasClave(palabrasClave);
        if (claves.isEmpty()) {
            claves = existente.map(DominioOficial::listaPalabrasClave)
                    .filter(l -> !l.isEmpty())
                    .orElse(List.of(Entidades.normalizar(nombreFinal).replaceAll("[^a-z0-9]", "")));
        }
        String usuario = AuditoriaService.usuarioActual();
        DominioOficial nuevo = repository.save(new DominioOficial(nombreFinal, host, String.join(",", claves),
                evidencia, usuario == null ? "sistema" : usuario, Instant.now(clock)));
        auditoria.registrar(CategoriaAuditoria.LISTA_BLANCA, "DOMINIO_REGISTRADO", host,
                "Entidad: %s · Palabras clave: %s · Fuente: %s".formatted(nombreFinal, nuevo.getPalabrasClave(),
                        evidencia));
        cargar();
        return nuevo;
    }

    /** HU-24: retira el dominio del análisis, conservando la fila y su historia. */
    @Transactional
    public DominioOficial retirar(Long id, String motivo) {
        String razon = motivo == null ? "" : motivo.trim();
        if (razon.length() < MINIMO_MOTIVO) {
            throw new IllegalArgumentException("Explica por qué se retira el dominio (al menos 10 caracteres).");
        }
        DominioOficial dominio = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("No existe el dominio indicado."));
        if (!dominio.isActivo()) {
            throw new IllegalArgumentException("El dominio ya estaba retirado.");
        }
        String usuario = AuditoriaService.usuarioActual();
        dominio.retirar(usuario == null ? "sistema" : usuario, Instant.now(clock), razon);
        repository.save(dominio);
        auditoria.registrar(CategoriaAuditoria.LISTA_BLANCA, "DOMINIO_RETIRADO", dominio.getDominio(),
                "Entidad: %s · Motivo: %s".formatted(dominio.getEntidad(), razon));
        cargar();
        return dominio;
    }

    /** "https://www.ViaBCP.com/login" → "viabcp.com". */
    static String normalizarDominio(String entrada) {
        if (entrada == null || entrada.isBlank()) {
            throw new IllegalArgumentException("Escribe el dominio.");
        }
        String d = entrada.trim().toLowerCase(Locale.ROOT).replaceFirst("^[a-z][a-z0-9+.-]*://", "");
        if (d.contains("@")) {
            throw new IllegalArgumentException("El dominio no puede contener «@».");
        }
        d = d.split("[/?#]", 2)[0].replaceFirst(":\\d+$", "").replaceAll("\\.+$", "");
        if (d.startsWith("www.")) {
            d = d.substring(4);
        }
        if (d.contains("xn--") || !d.chars().allMatch(c -> c < 128)) {
            throw new IllegalArgumentException("Los dominios con tildes o caracteres especiales no se registran: "
                    + "suelen usarse para imitar a otros.");
        }
        if (!DOMINIO.matcher(d).matches()) {
            throw new IllegalArgumentException("«%s» no es un dominio válido (ejemplo: viabcp.com).".formatted(d));
        }
        if (GENERICOS.contains(d)) {
            throw new IllegalArgumentException("«%s» es una terminación genérica, no el dominio de una entidad."
                    .formatted(d));
        }
        return d;
    }

    private static String nombreEntidad(String entidad) {
        String nombre = entidad == null ? "" : entidad.trim().replaceAll("\\s+", " ");
        if (nombre.length() < 2 || nombre.length() > 80) {
            throw new IllegalArgumentException("Escribe el nombre de la entidad (de 2 a 80 caracteres).");
        }
        return nombre;
    }

    private static List<String> palabrasClave(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        var claves = new LinkedHashSet<String>();
        for (String parte : texto.split("[,;\\s]+")) {
            String clave = Entidades.normalizar(parte).replaceAll("[^a-z0-9]", "");
            if (clave.isEmpty()) {
                continue;
            }
            if (clave.length() < 3) {
                throw new IllegalArgumentException("Cada palabra clave debe tener al menos 3 letras: «%s»."
                        .formatted(parte));
            }
            claves.add(clave);
        }
        return List.copyOf(claves);
    }
}
