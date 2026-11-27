package pe.phishguard.acceso;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Política de privacidad pública (sin sesión). Meta la exige para publicar la app de WhatsApp y responde a la
 * Ley N.º 29733 de Protección de Datos Personales: qué datos se tratan, para qué, quién los ve y cómo pedir su baja.
 */
@Controller
public class PrivacidadController {

    private final String contacto;

    public PrivacidadController(@Value("${phishguard.privacidad.contacto:}") String contacto) {
        this.contacto = contacto == null ? "" : contacto.strip();
    }

    @GetMapping("/privacidad")
    String privacidad(Model model) {
        model.addAttribute("contacto", contacto);
        return "privacidad";
    }
}
