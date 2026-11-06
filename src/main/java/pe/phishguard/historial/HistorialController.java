package pe.phishguard.historial;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import pe.phishguard.analisis.Analisis;
import pe.phishguard.analisis.NivelRiesgo;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;
import pe.phishguard.comprobante.ArchivoStorage;
import pe.phishguard.comprobante.Comprobante;
import pe.phishguard.comprobante.ComprobanteRepository;
import pe.phishguard.consulta.Consulta;
import pe.phishguard.consulta.ConsultaRepository;

import java.time.LocalDate;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** E06: historial (HU-19), búsqueda y filtros (HU-20), detalle y trazabilidad (HU-21). */
@Controller
public class HistorialController {

    private final HistorialService historial;
    private final ComprobanteRepository comprobantes;
    private final ConsultaRepository consultas;
    private final ArchivoStorage storage;
    private final AuditoriaService auditoria;

    public HistorialController(HistorialService historial, ComprobanteRepository comprobantes,
                               ConsultaRepository consultas, ArchivoStorage storage, AuditoriaService auditoria) {
        this.historial = historial;
        this.comprobantes = comprobantes;
        this.consultas = consultas;
        this.storage = storage;
        this.auditoria = auditoria;
    }

    @GetMapping("/panel/historial")
    String listar(@RequestParam(required = false) String q,
                  @RequestParam(required = false) Revision.Tipo tipo,
                  @RequestParam(required = false) NivelRiesgo nivel,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                  @RequestParam(defaultValue = "0") int pagina,
                  Model model) {
        String texto = q == null ? null : q.strip();
        if (texto != null && texto.length() > 100) {
            texto = texto.substring(0, 100);
        }
        var resultado = historial.buscar(new HistorialService.Filtro(texto, tipo, nivel, desde, hasta, pagina));
        model.addAttribute("pagina", resultado);
        model.addAttribute("q", texto);
        model.addAttribute("tipo", tipo);
        model.addAttribute("nivel", nivel);
        model.addAttribute("tipos", Revision.Tipo.values());
        model.addAttribute("niveles", NivelRiesgo.values());
        model.addAttribute("seccion", "historial");
        return "panel/historial";
    }

    @GetMapping("/panel/historial/comprobantes/{id}")
    String comprobante(@PathVariable Long id, Model model) {
        Comprobante c = comprobantes.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        auditoria.registrar(CategoriaAuditoria.HISTORIAL, "DETALLE_CONSULTADO", c.codigo(), "Detalle del comprobante");
        model.addAttribute("c", c);
        model.addAttribute("nivel", Analisis.comprobante(c.getEstado(), c.listaSenales()));
        model.addAttribute("estado", HistorialService.estado(c.getEstado()));
        model.addAttribute("anterior", c.getReenvioDe() == null ? null
                : comprobantes.findById(c.getReenvioDe()).orElse(null));
        model.addAttribute("reenvios", comprobantes.findByReenvioDeOrderByIdAsc(c.getId()));
        model.addAttribute("consulta", consultas.findFirstByComprobanteId(c.getId()).orElse(null));
        model.addAttribute("imagen", storage.leer(c.getRutaArchivo()).isPresent());
        model.addAttribute("accesos", auditoria.deObjetivo(c.codigo()));
        model.addAttribute("seccion", "historial");
        return "panel/comprobante";
    }

    @GetMapping("/panel/historial/comprobantes/{id}/imagen")
    ResponseEntity<byte[]> imagen(@PathVariable Long id) {
        Comprobante c = comprobantes.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        byte[] contenido = storage.leer(c.getRutaArchivo()).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(c.getMimeType() == null ? "image/jpeg" : c.getMimeType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(contenido);
    }

    @GetMapping("/panel/historial/consultas/{id}")
    String consulta(@PathVariable Long id, Model model) {
        Consulta c = consultas.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        auditoria.registrar(CategoriaAuditoria.HISTORIAL, "DETALLE_CONSULTADO", c.codigo(), "Detalle de la consulta");
        model.addAttribute("c", c);
        model.addAttribute("revision", HistorialService.revision(c));
        // Se vuelve a analizar con la lista blanca vigente: puede diferir del nivel registrado si la lista cambió
        model.addAttribute("analisis", Analisis.consulta(c.getTexto(), c.listaEnlaces()));
        model.addAttribute("captura", c.getComprobanteId() == null ? null
                : comprobantes.findById(c.getComprobanteId()).orElse(null));
        model.addAttribute("accesos", auditoria.deObjetivo(c.codigo()));
        model.addAttribute("seccion", "historial");
        return "panel/consulta";
    }
}
