package pe.phishguard.comprobante;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** HU-07 (experimental): rastros de editores de fotos en los metadatos. */
class DetectorEdicionImagenTest {

    private final DetectorEdicionImagen detector = new DetectorEdicionImagen();

    @Test
    void detectaElNombreDeUnEditorEnLosMetadatos() {
        byte[] jpeg = imagen("Exif\0\0MM\0*Software\0Adobe Photoshop 25.0 (Windows)\0");

        assertThat(detector.detectar(jpeg)).hasValueSatisfying(s -> {
            assertThat(s.tipo()).isEqualTo(Senal.Tipo.POSIBLE_EDICION);
            assertThat(s.esAlta()).isFalse();
            assertThat(s.detalle()).contains("Adobe Photoshop");
        });
        assertThat(detector.detectar(imagen("tEXtSoftware\0PicsArt Photo Studio"))).isPresent();
    }

    @Test
    void detectaUnHistorialDeEdicionXmp() {
        byte[] xmp = imagen("<xmpMM:History><rdf:Seq><rdf:li stEvt:action=\"saved\"/></rdf:Seq></xmpMM:History>");

        assertThat(detector.detectar(xmp)).hasValueSatisfying(s -> assertThat(s.detalle()).contains("historial"));
    }

    @Test
    void noMarcaUnaCapturaSinMetadatosDeEdicion() {
        assertThat(detector.detectar(imagen("Exif\0\0MM\0*Make\0samsung\0Model\0SM-A145M"))).isEmpty();
        assertThat(detector.detectar(new byte[0])).isEmpty();
        assertThat(detector.detectar(null)).isEmpty();
    }

    /** Encabezado JPEG + metadatos + datos de imagen simulados. */
    private static byte[] imagen(String metadatos) {
        byte[] meta = metadatos.getBytes(StandardCharsets.ISO_8859_1);
        byte[] datos = new byte[2 + meta.length + 1000];
        datos[0] = (byte) 0xFF;
        datos[1] = (byte) 0xD8;
        System.arraycopy(meta, 0, datos, 2, meta.length);
        return datos;
    }
}
