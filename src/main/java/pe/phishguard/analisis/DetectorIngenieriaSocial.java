package pe.phishguard.analisis;

import pe.phishguard.analisis.SenalRiesgo.Tipo;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HU-10: busca en el texto los trucos de ingeniería social más comunes en los SMS y chats fraudulentos.
 * Cada tipo se reporta una sola vez, citando la frase encontrada para que el trabajador la reconozca.
 */
public final class DetectorIngenieriaSocial {

    private record Regla(Tipo tipo, String explicacion, Pattern patron) { }

    private static final List<Regla> REGLAS = List.of(
            regla(Tipo.PIDE_DATOS, "Pide claves, códigos o datos de tarjeta, algo que ninguna entidad pide por mensaje",
                    "\\bclaves?\\b", "contrasenas?", "\\bcvv\\b", "\\btoken\\b", "\\bpin\\b",
                    "codigo (de )?(verificacion|validacion|seguridad|confirmacion)",
                    "codigo que (te|le) (llego|llegara|enviamos|enviaremos)",
                    "(datos|numero) de (tu|su) tarjeta"),
            regla(Tipo.URGENCIA, "Te apura para que no lo pienses",
                    "\\burgente", "\\binmediat[oa]", "\\bhoy mismo\\b", "\\b(vence|hasta|solo) hoy\\b",
                    "\\b(regularic|pagu|ingres|actualic|valid|verifiqu)e hoy\\b",
                    "(en las proximas |dentro de )?\\d{1,2} ?(horas|hrs|h)\\b", "\\bultimo aviso\\b",
                    "\\bultima oportunidad\\b", "\\ba la brevedad\\b", "\\bantes de las \\d"),
            regla(Tipo.AMENAZA, "Amenaza con un castigo para asustarte",
                    "\\bbloquead[oa]s?\\b", "\\bbloqueo\\b", "\\bsuspendid[oa]s?\\b", "\\bsuspension\\b",
                    "\\bclausura", "\\bembargo", "\\bmultas?\\b", "\\bdeudas?\\b", "\\bsancion", "\\binhabilitad",
                    "\\bdesactivad[oa]\\b", "cobranza coactiva"),
            regla(Tipo.PREMIO, "Ofrece un premio o devolución inesperada",
                    "\\bganaste\\b", "\\bganador[a]?\\b", "\\bpremios?\\b", "\\bsorteo\\b", "\\bbono\\b",
                    "\\breembolso\\b", "\\bdevolucion\\b", "\\bregalo\\b"),
            regla(Tipo.INVITA_A_ENTRAR, "Te pide entrar a un enlace para pagar o dar tus datos",
                    "ingres(a|e|ar|ando) (al|a este|en el|aqui)", "(haz|haga|dale) (click|clic)", "(click|clic) aqui",
                    "actualiz[ae] (tus|sus) datos", "verific[ae] (tu|su) cuenta", "valid[ae] (tu|su)",
                    "\\bregulari[zc][ae]", "\\bpag[ae] (aqui|en el|en este|en)\\b", "siguiente (enlace|link)"));

    private DetectorIngenieriaSocial() {
    }

    public static List<SenalRiesgo> detectar(String texto) {
        String t = Entidades.normalizar(texto);
        List<SenalRiesgo> senales = new ArrayList<>();
        for (Regla r : REGLAS) {
            Matcher m = r.patron().matcher(t);
            if (m.find()) {
                senales.add(new SenalRiesgo(r.tipo(), "%s («%s»).".formatted(r.explicacion(), m.group().trim())));
            }
        }
        return senales;
    }

    private static Regla regla(Tipo tipo, String explicacion, String... frases) {
        return new Regla(tipo, explicacion, Pattern.compile(String.join("|", frases)));
    }
}
