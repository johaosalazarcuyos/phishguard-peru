package pe.phishguard.listablanca;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.phishguard.analisis.AnalizadorEnlaces;

/** E07: consultar (HU-22), registrar (HU-23) y retirar (HU-24) dominios oficiales. */
@Controller
public class ListaBlancaController {

    private final ListaBlancaService service;

    public ListaBlancaController(ListaBlancaService service) {
        this.service = service;
    }

    @GetMapping("/panel/lista-blanca")
    String listar(@RequestParam(required = false) String q,
                  @RequestParam(defaultValue = "ACTIVOS") ListaBlancaService.Estado estado,
                  @RequestParam(required = false) String probar,
                  Model model) {
        model.addAttribute("dominios", service.listar(q, estado));
        model.addAttribute("entidades", service.entidades());
        model.addAttribute("q", q);
        model.addAttribute("estado", estado);
        model.addAttribute("estados", ListaBlancaService.Estado.values());
        if (probar != null && !probar.isBlank()) {
            String enlace = probar.strip();
            if (enlace.length() > 300) {
                enlace = enlace.substring(0, 300);
            }
            model.addAttribute("probar", enlace);
            model.addAttribute("prueba", AnalizadorEnlaces.analizar(enlace));
        }
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new Formulario("", "", "", ""));
        }
        model.addAttribute("seccion", "lista-blanca");
        return "panel/lista-blanca";
    }

    public record Formulario(String entidad, String dominio, String palabrasClave, String fuente) {
    }

    @PostMapping("/panel/lista-blanca")
    String registrar(@RequestParam String entidad, @RequestParam String dominio,
                     @RequestParam(required = false) String palabrasClave, @RequestParam String fuente,
                     RedirectAttributes redirect) {
        try {
            DominioOficial nuevo = service.registrar(entidad, dominio, palabrasClave, fuente);
            redirect.addFlashAttribute("exito", "Se registró %s para %s. El análisis ya lo reconoce como oficial."
                    .formatted(nuevo.getDominio(), nuevo.getEntidad()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            redirect.addFlashAttribute("form", new Formulario(entidad, dominio, palabrasClave, fuente));
        }
        return "redirect:/panel/lista-blanca";
    }

    @PostMapping("/panel/lista-blanca/{id}/retirar")
    String retirar(@PathVariable Long id, @RequestParam String motivo, RedirectAttributes redirect) {
        try {
            DominioOficial retirado = service.retirar(id, motivo);
            redirect.addFlashAttribute("exito", "Se retiró %s de %s. Queda en el historial de la lista."
                    .formatted(retirado.getDominio(), retirado.getEntidad()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/panel/lista-blanca";
    }
}
