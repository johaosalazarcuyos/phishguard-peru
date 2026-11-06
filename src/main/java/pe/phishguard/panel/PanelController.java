package pe.phishguard.panel;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.phishguard.auditoria.AuditoriaService;
import pe.phishguard.auditoria.CategoriaAuditoria;
import pe.phishguard.historial.HistorialService;

/** Inicio del panel y registro de auditoría (HU-25). */
@Controller
public class PanelController {

    private final HistorialService historial;
    private final AuditoriaService auditoria;

    public PanelController(HistorialService historial, AuditoriaService auditoria) {
        this.historial = historial;
        this.auditoria = auditoria;
    }

    @GetMapping("/panel")
    String inicio(Model model) {
        model.addAttribute("resumen", historial.resumen());
        model.addAttribute("seccion", "inicio");
        return "panel/inicio";
    }

    @GetMapping("/panel/auditoria")
    String auditoria(@RequestParam(required = false) CategoriaAuditoria categoria,
                     @RequestParam(defaultValue = "0") int pagina, Model model) {
        model.addAttribute("eventos", auditoria.listar(categoria, pagina));
        model.addAttribute("categoria", categoria);
        model.addAttribute("categorias", CategoriaAuditoria.values());
        model.addAttribute("seccion", "auditoria");
        return "panel/auditoria";
    }
}
