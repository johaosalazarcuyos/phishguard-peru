import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Genera casos de prueba FICTICIOS para probar el bot por WhatsApp.
 * <p>
 * Reproducen la DISPOSICIÓN DEL TEXTO de las constancias reales (lo que importa para el OCR), no su apariencia:
 * sin logos ni ilustraciones, y con una franja "CASO DE PRUEBA · FICTICIO" en cada imagen. Nombres, números y
 * dominios son inventados. Las fechas se calculan desde el momento de ejecución, así "hoy" siempre es hoy.
 * <p>
 * Uso, desde la carpeta del proyecto:  java docs/pruebas/GenerarCasosPrueba.java docs/pruebas/casos
 */
public class GenerarCasosPrueba {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final Color MORADO = new Color(0x6A, 0x1B, 0x9A);
    private static final Color MORADO_TEXTO = new Color(0x8E, 0x3C, 0xB0);
    private static final Color TEXTO = new Color(0x2E, 0x2A, 0x3B);
    private static final Color GRIS = new Color(0x6E, 0x6B, 0x78);
    private static final Color AZUL_OSCURO = new Color(0x0B, 0x1F, 0x4D);

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args.length > 0 ? args[0] : "docs/pruebas/casos");
        Files.createDirectories(dir);
        LocalDateTime ahora = LocalDateTime.now(LIMA);
        // Números de operación distintos en cada generación, para no chocar con pruebas anteriores.
        long base = 10_000_000 + (System.currentTimeMillis() / 60_000) % 89_999_999;
        String opBanco = "%012X".formatted(base * 2_654_435_761L & 0xFFFF_FFFF_FFFFL);

        guardar(yape(ahora.minusMinutes(4), "35", "Carlos Mén*", "472", op(base, 0)), dir, "01-yape-correcto.jpg");
        guardar(yape(ahora.minusMinutes(2), "35", "Carlos Mén*", "472", op(base, 0)), dir, "02-yape-operacion-repetida.jpg");
        guardar(yape(ahora.plusDays(2), "120", "Lucía Ram*", "905", op(base, 1)), dir, "03-yape-fecha-futura.jpg");
        guardar(yape(ahora.minusDays(6), "60", "Pedro Cas*", "318", op(base, 2)), dir, "04-yape-antiguo.jpg");
        guardar(yape(ahora.minusMinutes(3), "18.50", "Ana Gut*", null, op(base, 3)), dir, "05-yape-sin-codigo.jpg");
        guardar(bancoPlin(ahora, ahora.minusMinutes(5), "S/80.00", "Jorge Salinas", "4512", opBanco), dir, "06-plin-banco-correcto.jpg");
        guardar(bancoPlin(ahora, ahora.minusMinutes(1), "S/80.00", "Jorge Salinas", "4512", opBanco), dir, "07-plin-banco-operacion-repetida.jpg");
        guardar(borroso(yape(ahora.minusMinutes(1), "45", "María Tor*", "661", op(base, 5)), 10), dir, "08-yape-borroso.jpg");
        guardar(chatProveedor(), dir, "09-captura-chat-proveedor.jpg");
        guardar(foto(), dir, "10-foto-sin-texto.jpg");
        guardar(borroso(yape(ahora.minusMinutes(2), "27", "Rosa Pal*", "583", op(base, 6)), 3), dir, "11-yape-borroso-leve.jpg");
        guardar(movido(yape(ahora.minusMinutes(2), "52", "Luis Ver*", "746", op(base, 7)), 25), dir, "12-yape-movido.jpg");
        guardar(borroso(bancoPlin(ahora, ahora.minusMinutes(3), "S/45.00", "Elena Ríos", "2207",
                "%012X".formatted((base + 99) * 2_654_435_761L & 0xFFFF_FFFF_FFFFL)), 6), dir, "13-plin-banco-borroso.jpg");
        guardar(chatWhatsAppPhishing(ahora), dir, "14-chat-whatsapp-phishing.jpg");

        // Tanda de comprobantes "normales" de hoy (sin señales esperadas), la mitad con desenfoque leve.
        String[][] variados = {
                {"12.50", "Jorge Hua*", "214"}, {"8", "Milagros Qui*", "907"}, {"150", "Diego Tan*", "365"},
                {"1200", "Silvia Ram*", "482"}, {"3.90", "Kevin Lóp*", "731"}, {"65", "Patricia Sán*", "158"}};
        for (int i = 0; i < variados.length; i++) {
            String[] v = variados[i];
            var img = yape(ahora.minusMinutes(3 + i * 7L), v[0], v[1], v[2], op(base, 20 + i));
            boolean leve = i % 2 == 1;
            guardar(leve ? borroso(img, 3) : img, dir,
                    "%02d-yape-variado-%s%s.jpg".formatted(15 + i, v[1].split(" ")[0].toLowerCase(Locale.ROOT)
                            .replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o"), leve ? "-leve" : ""));
        }
        System.out.println("Casos generados en " + dir.toAbsolutePath());
    }

    private static String op(long base, int n) {
        return String.valueOf(base + n * 7919L);
    }

    // ---------- Constancia tipo Yape (tarjeta para compartir) ----------
    private static BufferedImage yape(LocalDateTime momento, String monto, String nombre, String codigo, String operacion) {
        var img = lienzo(910, 1340, MORADO);
        Graphics2D g = img.createGraphics();
        suavizar(g);
        // Cabecera: marco decorativo simple (sin la ilustración original).
        g.setColor(new Color(0x9C, 0x5C, 0xC4));
        g.setStroke(new BasicStroke(3));
        g.drawRect(40, 30, 830, 320);
        g.drawRect(55, 45, 800, 290);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD | Font.ITALIC, 70));
        g.drawString("yape", 130, 230);

        g.fillRoundRect(36, 388, 838, 850, 46, 46);
        g.setColor(MORADO_TEXTO);
        g.setFont(new Font("SansSerif", Font.BOLD, 40));
        g.drawString("¡Yapeaste!", 72, 480);
        g.setColor(TEXTO);
        g.setFont(new Font("SansSerif", Font.BOLD, 40));
        g.drawString("S/", 72, 572);
        g.setFont(new Font("SansSerif", Font.PLAIN, 112));
        g.drawString(conMiles(monto), 145, 612);
        g.setFont(new Font("SansSerif", Font.PLAIN, 40));
        g.drawString(nombre, 72, 692);

        g.setColor(GRIS);
        g.setFont(new Font("SansSerif", Font.PLAIN, 34));
        g.drawRect(76, 726, 22, 22);                       // ícono calendario
        String fecha = fechaCorta(momento);
        g.drawString(fecha, 112, 750);
        int x = 112 + g.getFontMetrics().stringWidth(fecha) + 18;
        g.drawString("|", x, 750);
        g.drawOval(x + 26, 724, 26, 26);                    // ícono reloj
        g.drawString(horaAmPm(momento), x + 64, 750);

        g.setColor(new Color(0xDD, 0xDB, 0xE2));
        g.draw(new Line2D.Double(70, 795, 840, 795));
        if (codigo != null) {
            g.setColor(GRIS);
            g.setFont(new Font("SansSerif", Font.BOLD, 26));
            g.drawString("CÓDIGO DE SEGURIDAD", 72, 857);
            g.setFont(new Font("SansSerif", Font.BOLD, 36));
            for (int i = 0; i < 3; i++) {
                int bx = 668 + i * 60;
                g.setColor(new Color(0xEE, 0xEC, 0xF2));
                g.fillRoundRect(bx, 822, 50, 50, 10, 10);
                g.setColor(TEXTO);
                g.drawString(String.valueOf(codigo.charAt(i)), bx + 15, 860);
            }
        }
        g.setColor(new Color(0xDD, 0xDB, 0xE2));
        g.draw(new Line2D.Double(70, 900, 840, 900));
        g.setColor(GRIS);
        g.setFont(new Font("SansSerif", Font.BOLD, 26));
        g.drawString("DATOS DE LA TRANSACCIÓN", 72, 965);
        g.setColor(TEXTO);
        g.setFont(new Font("SansSerif", Font.PLAIN, 34));
        filaDerecha(g, "Nro. de celular", "*** *** 853", 1035, 840);
        filaDerecha(g, "Destino", "Yape", 1097, 840);
        filaDerecha(g, "Nro. de operación", operacion, 1159, 840);
        franjaPrueba(g, img);
        g.dispose();
        return img;
    }

    // ---------- Constancia bancaria de envío a Plin (captura de pantalla) ----------
    private static BufferedImage bancoPlin(LocalDateTime captura, LocalDateTime momento, String monto, String nombre,
                                           String ultimos, String operacion) {
        var img = lienzo(590, 1280, Color.WHITE);
        Graphics2D g = img.createGraphics();
        suavizar(g);
        // Barra de estado del celular: su hora NO es la del comprobante.
        g.setColor(new Color(0x2E, 0x7D, 0x32));
        g.fillRect(0, 0, 590, 82);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        g.drawString(captura.format(DateTimeFormatter.ofPattern("h:mm")), 74, 54);
        g.drawString("5G", 455, 54);

        g.setColor(AZUL_OSCURO);
        g.setFont(new Font("SansSerif", Font.PLAIN, 24));
        g.drawString("Envío a contactos", 210, 138);
        g.setColor(new Color(0xE8, 0xFB, 0xEC));
        g.fillRoundRect(22, 232, 546, 386, 26, 26);
        g.setColor(new Color(0x1B, 0x5E, 0x20));
        g.fillOval(246, 266, 98, 98);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(10));
        g.drawLine(270, 316, 288, 336);
        g.drawLine(288, 336, 322, 296);
        g.setColor(AZUL_OSCURO);
        g.setFont(new Font("Serif", Font.BOLD, 50));
        centrado(g, "Operación exitosa", 435, 590);
        g.setFont(new Font("SansSerif", Font.BOLD, 21));
        centrado(g, fechaLarga(momento), 482, 590);
        g.setFont(new Font("SansSerif", Font.PLAIN, 21));
        centrado(g, "Importe enviado", 516, 590);
        g.setFont(new Font("SansSerif", Font.PLAIN, 54));
        centrado(g, monto, 582, 590);

        g.setColor(new Color(0xF5, 0xF5, 0xF7));
        g.fillRoundRect(22, 642, 546, 428, 26, 26);
        g.setColor(TEXTO);
        g.setFont(new Font("SansSerif", Font.PLAIN, 21));
        Font negrita = new Font("SansSerif", Font.BOLD, 21);
        fila(g, "Entidad de destino", "Plin", 686, negrita);
        fila(g, "Comisión", "S/ 0.00", 740, negrita);
        fila(g, "Número de operación", operacion, 794, negrita);
        fila(g, "Tipo de operación", "Envío a contactos", 848, negrita);
        fila(g, "Contacto", nombre, 902, negrita);
        filaDerecha(g, "", "•" + ultimos, 942, 546);
        fila(g, "Cuenta de origen", "Cuenta sueldo", 996, negrita);
        filaDerecha(g, "", "•9031", 1036, 546);
        franjaPrueba(g, img);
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
        franjaPrueba(g, img);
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

    // ---------- Utilidades ----------

    /** Marca visible: estas imágenes no deben poder pasar por constancias reales. */
    private static void franjaPrueba(Graphics2D g, BufferedImage img) {
        int h = 46;
        g.setColor(new Color(0xC6, 0x28, 0x28));
        g.fillRect(0, img.getHeight() - h, img.getWidth(), h);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        centrado(g, "CASO DE PRUEBA · FICTICIO · NO VÁLIDO", img.getHeight() - 15, img.getWidth());
    }

    private static String conMiles(String monto) {
        String[] partes = monto.split("\\.");
        String enteros = String.format(Locale.US, "%,d", Long.parseLong(partes[0]));
        return partes.length > 1 ? enteros + "." + partes[1] : enteros;
    }

    private static String fechaCorta(LocalDateTime m) {
        String mes = m.format(DateTimeFormatter.ofPattern("MMM", ES)).replace(".", "");
        return "%d %s. %d".formatted(m.getDayOfMonth(), mes, m.getYear());
    }

    private static String fechaLarga(LocalDateTime m) {
        return "%d %s %d, %s h".formatted(m.getDayOfMonth(), m.format(DateTimeFormatter.ofPattern("MMMM", ES)),
                m.getYear(), m.format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    private static String horaAmPm(LocalDateTime m) {
        return m.format(DateTimeFormatter.ofPattern("h:mm")) + (m.getHour() < 12 ? " a.m." : " p.m.");
    }

    // ---------- Chat de WhatsApp: falso soporte que pide validar la cuenta (phishing) ----------
    private static BufferedImage chatWhatsAppPhishing(LocalDateTime ahora) {
        var img = lienzo(720, 1280, new Color(0xEF, 0xEA, 0xE2));
        Graphics2D g = img.createGraphics();
        suavizar(g);
        // Barra de estado y cabecera del chat.
        g.setColor(new Color(0x07, 0x5E, 0x54));
        g.fillRect(0, 0, 720, 190);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 26));
        g.drawString(ahora.format(DateTimeFormatter.ofPattern("h:mm")), 40, 45);
        g.setColor(new Color(0xB0, 0xBE, 0xC5));
        g.fillOval(40, 90, 70, 70);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 32));
        g.drawString("Soporte Yape Perú ✔", 130, 125);
        g.setFont(new Font("SansSerif", Font.PLAIN, 22));
        g.drawString("+51 9XX XXX 731 · en línea", 130, 160);

        String hora = ahora.minusMinutes(6).format(DateTimeFormatter.ofPattern("h:mm")) + (ahora.getHour() < 12 ? " a. m." : " p. m.");
        int y = burbuja(g, 230, false, hora,
                "Hola, le saludamos del área de",
                "seguridad de Yape. Detectamos un",
                "inicio de sesión sospechoso y su",
                "cuenta será BLOQUEADA en 2 horas.");
        y = burbuja(g, y + 24, false, hora,
                "Para evitarlo, valide sus datos aquí:",
                "yape-validacion-cuentas.com/seguridad");
        y = burbuja(g, y + 24, false, hora,
                "Luego envíenos el código de 6",
                "dígitos que le llegará por SMS.",
                "No lo comparta con nadie más.");
        burbuja(g, y + 24, true, hora, "¿Es en serio? Uso Yape para", "cobrar en mi tienda");
        franjaPrueba(g, img);
        g.dispose();
        return img;
    }

    /** Burbuja de chat; devuelve la coordenada y de su borde inferior. */
    private static int burbuja(Graphics2D g, int y, boolean propio, String hora, String... lineas) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 28));
        int ancho = 0;
        for (String l : lineas) {
            ancho = Math.max(ancho, g.getFontMetrics().stringWidth(l));
        }
        ancho += 60;
        int alto = lineas.length * 40 + 54;
        int x = propio ? 720 - 30 - ancho : 30;
        g.setColor(propio ? new Color(0xD9, 0xFD, 0xD3) : Color.WHITE);
        g.fillRoundRect(x, y, ancho, alto, 24, 24);
        g.setColor(TEXTO);
        int ly = y + 42;
        for (String l : lineas) {
            g.drawString(l, x + 26, ly);
            ly += 40;
        }
        g.setColor(GRIS);
        g.setFont(new Font("SansSerif", Font.PLAIN, 20));
        g.drawString(hora, x + ancho - 20 - g.getFontMetrics().stringWidth(hora), y + alto - 14);
        return y + alto;
    }

    /** Foto movida: desenfoque horizontal, como cuando la mano tiembla al tomar la foto. */
    private static BufferedImage movido(BufferedImage original, int pixeles) {
        float[] nucleo = new float[pixeles];
        java.util.Arrays.fill(nucleo, 1f / pixeles);
        var op = new java.awt.image.ConvolveOp(new java.awt.image.Kernel(pixeles, 1, nucleo),
                java.awt.image.ConvolveOp.EDGE_NO_OP, null);
        var destino = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_INT_RGB);
        return op.filter(original, destino);
    }

    /** Borroso: reduce la resolución "factor" veces y la vuelve a ampliar, como una foto tomada de lejos. */
    private static BufferedImage borroso(BufferedImage original, int factor) {
        int w = original.getWidth() / factor, h = original.getHeight() / factor;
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

    private static void fila(Graphics2D g, String etiqueta, String valor, int y, Font fuenteValor) {
        Font normal = g.getFont();
        g.drawString(etiqueta, 44, y);
        g.setFont(fuenteValor);
        g.drawString(valor, 546 - g.getFontMetrics().stringWidth(valor), y);
        g.setFont(normal);
    }

    private static void filaDerecha(Graphics2D g, String etiqueta, String valor, int y, int derecha) {
        if (!etiqueta.isEmpty()) {
            g.drawString(etiqueta, 72, y);
        }
        g.drawString(valor, derecha - g.getFontMetrics().stringWidth(valor), y);
    }

    private static void centrado(Graphics2D g, String texto, int y, int ancho) {
        g.drawString(texto, (ancho - g.getFontMetrics().stringWidth(texto)) / 2, y);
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
