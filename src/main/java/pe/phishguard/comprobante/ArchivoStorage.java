package pe.phishguard.comprobante;

import org.springframework.stereotype.Component;
import pe.phishguard.config.StorageProperties;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Guarda las imágenes en disco local. En producción puede reemplazarse por un bucket.
 */
@Component
public class ArchivoStorage {

    private final Path baseDir;

    public ArchivoStorage(StorageProperties props) {
        this.baseDir = Path.of(props.storageDir()).toAbsolutePath().normalize();
    }

    public String guardar(byte[] contenido, String mimeType) {
        LocalDate hoy = LocalDate.now();
        Path dir = baseDir.resolve("%d/%02d".formatted(hoy.getYear(), hoy.getMonthValue()));
        Path destino = dir.resolve(UUID.randomUUID() + extension(mimeType));
        try {
            Files.createDirectories(dir);
            Files.write(destino, contenido);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el comprobante", e);
        }
        return baseDir.relativize(destino).toString().replace('\\', '/');
    }

    /**
     * HU-21: lee una imagen guardada para mostrarla en el panel. La ruta viene de la base de datos, pero igual se
     * comprueba que no salga de la carpeta de comprobantes. Vacío si el archivo ya no existe (disco efímero).
     */
    public Optional<byte[]> leer(String rutaRelativa) {
        if (rutaRelativa == null || rutaRelativa.isBlank()) {
            return Optional.empty();
        }
        Path archivo = baseDir.resolve(rutaRelativa).normalize();
        if (!archivo.startsWith(baseDir) || !Files.isRegularFile(archivo)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(archivo));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static String extension(String mimeType) {
        return switch (mimeType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
    }
}
