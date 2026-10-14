import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Genera la captura de un SMS fraudulento FICTICIO (dominio inventado) para probar la HU-03.
 * Uso: java GenerarSmsFicticio.java sms-ficticio.jpg
 */
public class GenerarSmsFicticio {
    public static void main(String[] args) throws Exception {
        int w = 720, h = 900;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xF2, 0xF2, 0xF7));
        g.fillRect(0, 0, w, h);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, 140);
        g.setColor(new Color(0x1C, 0x1C, 0x1E));
        g.setFont(new Font("SansSerif", Font.BOLD, 40));
        g.drawString("SUNAT-AVISO", 220, 90);

        g.setColor(new Color(0xE5, 0xE5, 0xEA));
        g.fillRoundRect(40, 200, 620, 420, 40, 40);
        g.setColor(new Color(0x1C, 0x1C, 0x1E));
        g.setFont(new Font("SansSerif", Font.PLAIN, 34));
        String[] lineas = {
                "SUNAT: Estimado contribuyente,",
                "su RUC tiene una deuda pendiente",
                "de S/ 1,280.00. Regularice hoy",
                "para evitar la clausura de su",
                "negocio ingresando a:",
                "sunat-pagos-online.com/deuda",
                "Atte. Mesa de Partes Virtual"};
        int y = 270;
        for (String l : lineas) {
            g.drawString(l, 75, y);
            y += 50;
        }
        g.setFont(new Font("SansSerif", Font.PLAIN, 26));
        g.setColor(new Color(0x8E, 0x8E, 0x93));
        g.drawString("Hoy 10:42 a. m.", 75, 660);
        g.dispose();
        ImageIO.write(img, "jpg", new File(args[0]));
    }
}
