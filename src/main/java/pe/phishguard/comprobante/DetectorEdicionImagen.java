package pe.phishguard.comprobante;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * HU-07 (experimental): busca en los metadatos de la imagen rastros de un editor de fotos. Una captura de
 * Yape o Plin sale del celular sin pasar por Photoshop, PicsArt o Canva; si aparece uno, conviene revisar.
 * <p>
 * Limitaciones: WhatsApp suele quitar los metadatos de las fotos (no de las enviadas como documento), así que
 * no encontrar rastros no prueba nada. Es una señal media, nunca una prueba de fraude.
 */
@Component
public class DetectorEdicionImagen {

    /** Los metadatos (EXIF, XMP, bloques de texto PNG) están al inicio del archivo. */
    private static final int BYTES_REVISADOS = 256 * 1024;

    /** Firma en los metadatos → nombre del editor que se muestra. */
    private static final List<String[]> EDITORES = List.of(
            new String[]{"photoshop", "Adobe Photoshop"},
            new String[]{"lightroom", "Adobe Lightroom"},
            new String[]{"adobe express", "Adobe Express"},
            new String[]{"gimp", "GIMP"},
            new String[]{"picsart", "PicsArt"},
            new String[]{"snapseed", "Snapseed"},
            new String[]{"canva", "Canva"},
            new String[]{"pixlr", "Pixlr"},
            new String[]{"fotor", "Fotor"},
            new String[]{"photodirector", "PhotoDirector"},
            new String[]{"polarr", "Polarr"},
            new String[]{"paint.net", "Paint.NET"},
            new String[]{"affinity photo", "Affinity Photo"},
            new String[]{"photopea", "Photopea"});

    public Optional<Senal> detectar(byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            return Optional.empty();
        }
        // ISO-8859-1 conserva cada byte como un carácter: sirve para buscar texto ASCII dentro de datos binarios
        String cabecera = new String(contenido, 0, Math.min(contenido.length, BYTES_REVISADOS),
                StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        for (String[] editor : EDITORES) {
            if (cabecera.contains(editor[0])) {
                return Optional.of(new Senal(Senal.Tipo.POSIBLE_EDICION, ("La imagen tiene rastros de %s. "
                        + "Una captura tomada en el celular no pasa por un editor de fotos: revisa el pago en la app.")
                        .formatted(editor[1])));
            }
        }
        if (cabecera.contains("xmpmm:history") && cabecera.contains("stevt:action=\"saved\"")) {
            return Optional.of(new Senal(Senal.Tipo.POSIBLE_EDICION, "La imagen guarda un historial de "
                    + "ediciones. Una captura tomada en el celular no lo tiene: revisa el pago en la app."));
        }
        return Optional.empty();
    }
}
