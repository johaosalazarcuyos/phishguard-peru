import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Genera un comprobante Yape FICTICIO con la fecha y hora actuales de Perú, para probar la verificación del pago con
 * el agente móvil (el bot cruza el comprobante con un ingreso del mismo monto, ±10 minutos).
 * Uso: java docs/pruebas/GenerarComprobanteAhora.java salida.jpg 35.00 "Juan Perez"
 */
public class GenerarComprobanteAhora {
    public static void main(String[] args) throws Exception {
        String monto = args.length > 1 ? args[1] : "35.00";
        String nombre = args.length > 2 ? args[2] : "Juan Perez";
        ZonedDateTime ahora = ZonedDateTime.now(ZoneId.of("America/Lima"));
        String fecha = ahora.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-PE")))
                .replace("..", ".");
        String hora = ahora.format(DateTimeFormatter.ofPattern("h:mm", Locale.ROOT))
                + (ahora.getHour() < 12 ? " a.m." : " p.m.");
        String operacion = String.valueOf(ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));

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
        g.drawString("S/ " + monto, 70, 430);
        g.setFont(new Font("SansSerif", Font.PLAIN, 36));
        g.drawString(nombre, 70, 500);
        g.drawString(fecha + "  |  " + hora, 70, 560);
        g.setFont(new Font("SansSerif", Font.BOLD, 26));
        g.drawString("CÓDIGO DE SEGURIDAD", 70, 650);
        g.setFont(new Font("SansSerif", Font.BOLD, 38));
        g.drawString("4   7   2", 500, 652);
        g.setFont(new Font("SansSerif", Font.BOLD, 24));
        g.drawString("DATOS DE LA TRANSACCIÓN", 70, 740);
        g.setFont(new Font("SansSerif", Font.PLAIN, 32));
        g.drawString("Nro. de celular", 70, 800);
        g.drawString("*** *** 853", 470, 800);
        g.drawString("Destino", 70, 860);
        g.drawString("Yape", 580, 860);
        g.drawString("Nro. de operación", 70, 920);
        g.drawString(operacion, 500, 920);
        g.dispose();
        ImageIO.write(img, "jpg", new File(args[0]));
        System.out.println("Comprobante ficticio: S/ " + monto + " — " + nombre + " — " + fecha + " " + hora + " — op. " + operacion);
    }
}
