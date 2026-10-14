import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** Genera un comprobante Yape FICTICIO para probar el OCR sin enviar datos reales a terceros. */
public class GenerarComprobante {
    public static void main(String[] args) throws Exception {
        int w = 720, h = 1000;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x74, 0x1A, 0x8C));
        g.fillRect(0, 0, w, h);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 54));
        g.drawString("yape", 60, 140);
        g.fillRoundRect(30, 240, w - 60, 720, 40, 40);

        g.setColor(new Color(0x74, 0x1A, 0x8C));
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("¡Yapeaste!", 70, 320);
        g.setColor(new Color(0x2E, 0x2A, 0x3B));
        g.setFont(new Font("SansSerif", Font.PLAIN, 84));
        g.drawString("S/ 1,500", 70, 430);
        g.setFont(new Font("SansSerif", Font.PLAIN, 36));
        g.drawString("Rosa Pér*", 70, 500);
        g.drawString("12 oct. 2026  |  6:56 p.m.", 70, 560);
        g.setFont(new Font("SansSerif", Font.BOLD, 26));
        g.drawString("CÓDIGO DE SEGURIDAD", 70, 650);
        g.setFont(new Font("SansSerif", Font.BOLD, 38));
        g.drawString("1   5   8", 500, 652);
        g.setFont(new Font("SansSerif", Font.BOLD, 24));
        g.drawString("DATOS DE LA TRANSACCIÓN", 70, 740);
        g.setFont(new Font("SansSerif", Font.PLAIN, 32));
        g.drawString("Nro. de celular", 70, 800);
        g.drawString("*** *** 853", 470, 800);
        g.drawString("Destino", 70, 860);
        g.drawString("Yape", 580, 860);
        g.drawString("Nro. de operación", 70, 920);
        g.drawString("26043158", 500, 920);
        g.dispose();
        ImageIO.write(img, "jpg", new File(args[0]));
    }
}
