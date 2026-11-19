package pe.phishguard.ingresos;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDate;

/** Ingresos de Yape/Plin registrados por el agente móvil, reporte del día y celulares vinculados. */
@Controller
public class IngresosController {

    private final ReporteService reportes;
    private final DispositivoService dispositivos;
    private final Clock clock;

    public IngresosController(ReporteService reportes, DispositivoService dispositivos, Clock clock) {
        this.reportes = reportes;
        this.dispositivos = dispositivos;
        this.clock = clock;
    }

    @GetMapping("/panel/ingresos")
    String ver(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
               Model model) {
        LocalDate hoy = LocalDate.now(clock);
        LocalDate dia = fecha == null || fecha.isAfter(hoy) ? hoy : fecha;
        model.addAttribute("fecha", dia);
        model.addAttribute("esHoy", dia.equals(hoy));
        model.addAttribute("reporte", reportes.generar(dia));
        model.addAttribute("dispositivos", dispositivos.listar());
        model.addAttribute("hayAgente", dispositivos.hayAgenteActivo());
        model.addAttribute("seccion", "ingresos");
        return "panel/ingresos";
    }

    @PostMapping("/panel/ingresos/dispositivos")
    String crear(@RequestParam String nombre, RedirectAttributes redirect) {
        try {
            var nuevo = dispositivos.crear(nombre);
            redirect.addFlashAttribute("codigo", nuevo.codigo());
            redirect.addFlashAttribute("codigoPara", nuevo.dispositivo().getNombre());
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/panel/ingresos";
    }

    @PostMapping("/panel/ingresos/dispositivos/{id}/revocar")
    String revocar(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            var d = dispositivos.revocar(id);
            redirect.addFlashAttribute("exito", "Se desvinculó «%s». Ese celular ya no puede enviar ingresos."
                    .formatted(d.getNombre()));
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/panel/ingresos";
    }
}
