import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Genera casos de prueba FICTICIOS (nombres, números y dominios inventados) para probar el bot por WhatsApp.
 * Las fechas se calculan desde el momento de ejecución, así "hoy" siempre es hoy.
 * <p>
 * Uso, desde la carpeta del proyecto:  java docs/pruebas/GenerarCasosPrueba.java docs/pruebas/casos
 */
public class GenerarCasosPrueba {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final Color MORADO = new Color(0x74, 0x1A, 0x8C);
    private static final Color TEXTO = new Color(0x2E, 0x2A, 0x3B);

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args.length > 0 ? args[0] : "docs/pruebas/casos");
        Files.createDirectories(dir);
        LocalDateTime ahora = LocalDateTime.now(LIMA);
        // Número de operación distinto en cada generación, para no chocar con pruebas anteriores.
        String operacion = String.valueOf(10_000_000 + (System.currentTimeMillis() / 60_000) % 89_999_999);

        guardar(yape(ahora.minusMinutes(4), "S/ 35", "Carlos Mén*", "472", operacion), dir, "01-yape-correcto.jpg");
        guardar(yape(ahora.minusMinutes(2), "S/ 35", "Carlos Mén*", "472", operacion), dir, "02-yape-operacion-repetida.jpg");
        guardar(yape(ahora.plusDays(2), "S/ 120", "Lucía Ram*", "905", siguiente(operacion, 1)), dir, "03-yape-fecha-futura.jpg");
        guardar(yape(ahora.minusDays(6), "S/ 60", "Pedro Cas*", "318", siguiente(operacion, 2)), dir, "04-yape-antiguo.jpg");
        guardar(yape(ahora.minusMinutes(3), "S/ 18.50", "Ana Gut*", null, siguiente(operacion, 3)), dir, "05-yape-sin-codigo.jpg");
        guardar(plin(ahora.minusMinutes(5), "S/ 80.00", "Jorge Salinas", siguiente(operacion, 4)), dir, "06-plin-correcto.jpg");
        guardar(borroso(yape(ahora.minusMinutes(1), "S/ 45", "María Tor*", "661", siguiente(operacion, 5))), dir, "07-yape-borroso.jpg");
        guardar(chatProveedor(), dir, "08-captura-chat-proveedor.jpg");
        guardar(foto(), dir, "09-foto-sin-texto.jpg");
        System.out.println("Casos generados en " + dir.toAbsolutePath() + " (operación base " + operacion + ")");
    }

    private static String siguiente(String operacion, int n) {
        return String.valueOf(Long.parseLong(operacion) + n * 7919L);
    }

    // ---------- Comprobante Yape ----------
    private static BufferedImage yape(LocalDateTime momento, String monto, String nombre, String codigo, String operacion) {
        var img = lienzo(720, 1000, MORADO);
        Graphics2D g = img.createGraphics();
        suavizar(g);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 54));
        g.drawString("yape", 60, 140);
        g.fillRoundRect(30, 240, 660, 720, 40, 40);
        g.setColor(MORADO);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("¡Yapeaste!", 70, 320);
        g.setColor(TEXTO);
        g.setFont(new Font("SansSerif", Font.PLAIN, 84));
        g.drawString(monto, 70, 430);
        g.setFont(new Font("SansSerif", Font.PLAIN, 36));
        g.drawString(nombre, 70, 500);
        g.drawString(fechaYape(momento), 70, 560);
        int y = 650;
        if (codigo != null) {
            g.setFont(new Font("SansSerif", Font.BOLD, 26));
            g.drawString("CÓDIGO DE SEGURIDAD", 70, y);
            g.setFont(new Font("SansSerif", Font.BOLD, 38));
            g.drawString(String.join("   ", codigo.split("")), 500, y + 2);
        }
        g.setFont(new Font("SansSerif", Font.BOLD, 24));
        g.drawString("DATOS DE LA TRANSACCIÓN", 70, 740);
        g.setFont(new Font("SansSerif", Font.PLAIN, 32));
        filaDerecha(g, "Nro. de celular", "*** *** 853", 800);
        filaDerecha(g, "Destino", "Yape", 860);
        filaDerecha(g, "Nro. de operación", operacion, 920);
        g.dispose();
        return img;
    }

    private static String fechaYape(LocalDateTime m) {
        String mes = m.format(DateTimeFormatter.ofPattern("MMM", ES)).replace(".", "");
        String hora = m.format(DateTimeFormatter.ofPattern("h:mm", ES)) + (m.getHour() < 12 ? " a.m." : " p.m.");
        return "%d %s. %d  |  %s".formatted(m.getDayOfMonth(), mes, m.getYear(), hora);
    }

    // ---------- Comprobante Plin ----------
    private static BufferedImage plin(LocalDateTime momento, String monto, String nombre, String operacion) {
        var img = lienzo(720, 1000, new Color(0x00, 0xB4, 0xC5));
        Graphics2D g = img.createGraphics();
        suavizar(g);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 60));
        g.drawString("plin", 60, 140);
        g.fillRoundRect(30, 220, 660, 720, 40, 40);
        g.setColor(new Color(0x00, 0x7A, 0x87));
        g.setFont(new Font("SansSerif", Font.BOLD, 40));
        g.drawString("¡Pago exitoso!", 70, 310);
        g.setColor(TEXTO);
        g.setFont(new Font("SansSerif", Font.PLAIN, 84));
        g.drawString(monto, 70, 430);
        g.setFont(new Font("SansSerif", Font.PLAIN, 38));
        g.drawString(nombre, 70, 510);
        g.setFont(new Font("SansSerif", Font.PLAIN, 30));
        g.drawString("Fecha y hora", 70, 610);
        g.drawString(momento.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")), 70, 655);
        g.drawString("Nro. de operación: " + operacion, 70, 760);
        g.drawString("Destino: BBVA", 70, 820);
        g.dispose();
        return img;
    }

    // ---------- Captura de chat de un falso proveedor ----------
    private static BufferedImage chatProveedor() {
        var img = lienzo(720, 900, new Color(0xEC, 0xE5, 0xDD));
        Graphics2D g = img.createGraphics();
        suavizar(g);
        g.setColor(new Color(0x07, 0x5E, 0x54));
        g.fillRect(0, 0, 720, 120);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 36));
        g.drawString("Distribuidora Andina SAC", 40, 75);
        g.fillRoundRect(40, 180, 620, 430, 30, 30);
        g.setColor(TEXTO);
        g.setFont(new Font("SansSerif", Font.PLAIN, 32));
        String[] lineas = {
                "Buenas tardes, le escribimos de",
                "Distribuidora Andina. Cambiamos",
                "de cuenta. Para su próximo pedido",
                "registre el pago aquí:",
                "pagos-distribuidora-andina.xyz/pedido",
                "Si no actualiza hoy, se anula",
                "su pedido. Gracias."};
        int y = 240;
        for (String l : lineas) {
            g.drawString(l, 70, y);
            y += 50;
        }
        g.setColor(new Color(0x8E, 0x8E, 0x93));
        g.setFont(new Font("SansSerif", Font.PLAIN, 24));
        g.drawString("4:15 p. m.", 540, 590);
        g.dispose();
        return img;
    }

    // ---------- Foto sin texto (no es comprobante ni captura) ----------
    private static BufferedImage foto() {
        var img = lienzo(720, 720, new Color(0x87, 0xCE, 0xEB));
        Graphics2D g = img.createGraphics();
        suavizar(g);
        g.setColor(new Color(0xFF, 0xD7, 0x00));
        g.fillOval(480, 80, 140, 140);
        g.setColor(new Color(0x3C, 0x8D, 0x2F));
        g.fillRect(0, 480, 720, 240);
        g.setColor(new Color(0x8B, 0x5A, 0x2B));
        g.fillRect(150, 300, 40, 200);
        g.setColor(new Color(0x2E, 0x7D, 0x32));
        g.fillOval(80, 180, 180, 180);
        g.dispose();
        return img;
    }

    /** Reduce mucho la resolución y la vuelve a ampliar: simula una foto movida o tomada de lejos. */
    private static BufferedImage borroso(BufferedImage original) {
        int w = original.getWidth() / 9, h = original.getHeight() / 9;
        var chica = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = chica.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(original, 0, 0, w, h, null);
        g.dispose();
        var grande = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_INT_RGB);
        g = grande.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(chica, 0, 0, original.getWidth(), original.getHeight(), null);
        g.dispose();
        return grande;
    }

    private static void filaDerecha(Graphics2D g, String etiqueta, String valor, int y) {
        g.drawString(etiqueta, 70, y);
        int ancho = g.getFontMetrics().stringWidth(valor);
        g.drawString(valor, 650 - ancho, y);
    }

    private static BufferedImage lienzo(int w, int h, Color fondo) {
        var img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(fondo);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return img;
    }

    private static void suavizar(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    }

    private static void guardar(BufferedImage img, Path dir, String nombre) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(new File(dir.toFile(), nombre))) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.9f);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
    }
}
