package com.algorithmstudio;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public class GenerateIcons {

    public static void main(String[] args) throws Exception {
        int[] sizes = {16, 32, 48, 64, 128, 256};
        File dir = new File("src/main/resources/com/algorithmstudio/images");
        if (!dir.exists()) dir.mkdirs();

        BufferedImage[] images = new BufferedImage[sizes.length];

        for (int i = 0; i < sizes.length; i++) {
            int size = sizes[i];
            BufferedImage img = createIconImage(size);
            images[i] = img;
            File out = new File(dir, "app-icon-" + size + ".png");
            ImageIO.write(img, "PNG", out);
            System.out.println("Generated: " + out.getAbsolutePath());
        }

        // Also save default app-icon.png (256x256)
        ImageIO.write(images[images.length - 1], "PNG", new File(dir, "app-icon.png"));

        // Generate multi-resolution .ico file
        writeIcoFile(images, new File(dir, "app-icon.ico"));
        writeIcoFile(images, new File("app-icon.ico"));
        System.out.println("Generated multi-resolution app-icon.ico successfully.");
    }

    private static BufferedImage createIconImage(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // Background rounded rectangle with sleek brand gradient
        double arc = size * 0.22;
        RoundRectangle2D bg = new RoundRectangle2D.Double(0.5, 0.5, size - 1, size - 1, arc, arc);

        GradientPaint gradient = new GradientPaint(
                0, 0, new Color(0x25, 0x63, 0xEB), // Royal blue / Indigo
                size, size, new Color(0x1D, 0x4E, 0xD8) // Deep blue
        );
        g2.setPaint(gradient);
        g2.fill(bg);

        // Subtle inner border
        g2.setColor(new Color(255, 255, 255, 40));
        g2.setStroke(new BasicStroke((float) Math.max(1.0, size * 0.02)));
        g2.draw(bg);

        // Draw Algorithm Studio vector glyph (Graph nodes + path connections)
        // Scaled to fit comfortably inside the center 60% of the box
        double cx = size / 2.0;
        double cy = size / 2.0;
        double r = size * 0.28;

        // 3 primary graph nodes: top-center, bottom-left, bottom-right
        double n1x = cx;
        double n1y = cy - r * 0.85;

        double n2x = cx - r * 0.85;
        double n2y = cy + r * 0.75;

        double n3x = cx + r * 0.85;
        double n3y = cy + r * 0.75;

        // Connecting edges
        float strokeW = (float) Math.max(1.5, size * 0.075);
        g2.setStroke(new BasicStroke(strokeW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        // Edge 1: n1 to n2
        g2.setColor(new Color(255, 255, 255, 200));
        g2.drawLine((int) n1x, (int) n1y, (int) n2x, (int) n2y);

        // Edge 2: n2 to n3
        g2.drawLine((int) n2x, (int) n2y, (int) n3x, (int) n3y);

        // Edge 3: n1 to n3 (highlighted path - bright white)
        g2.setColor(Color.WHITE);
        g2.drawLine((int) n1x, (int) n1y, (int) n3x, (int) n3y);

        // Center hub node
        double hubX = cx;
        double hubY = cy + r * 0.15;
        g2.setColor(new Color(255, 255, 255, 180));
        g2.drawLine((int) n1x, (int) n1y, (int) hubX, (int) hubY);
        g2.drawLine((int) n2x, (int) n2y, (int) hubX, (int) hubY);

        // Nodes
        double nodeR = Math.max(2.0, size * 0.09);
        drawNode(g2, n1x, n1y, nodeR, Color.WHITE);
        drawNode(g2, n2x, n2y, nodeR, new Color(0x93, 0xC5, 0xFD)); // Light cyan/blue
        drawNode(g2, n3x, n3y, nodeR, Color.WHITE);
        drawNode(g2, hubX, hubY, nodeR * 0.85, new Color(0x60, 0xA5, 0xFA));

        g2.dispose();
        return img;
    }

    private static void drawNode(Graphics2D g2, double x, double y, double r, Color color) {
        g2.setColor(color);
        g2.fillOval((int) (x - r), (int) (y - r), (int) (r * 2), (int) (r * 2));
    }

    /**
     * Writes standard Windows ICO file format supporting multiple image resolutions.
     */
    private static void writeIcoFile(BufferedImage[] images, File icoFile) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        // ICO Header: 6 bytes
        // Reserved (2 bytes) = 0
        baos.write(0); baos.write(0);
        // Type (2 bytes) = 1 (ICO)
        baos.write(1); baos.write(0);
        // Number of images (2 bytes)
        baos.write(images.length & 0xFF); baos.write((images.length >> 8) & 0xFF);

        byte[][] pngBytes = new byte[images.length][];
        for (int i = 0; i < images.length; i++) {
            ByteArrayOutputStream pbaos = new ByteArrayOutputStream();
            ImageIO.write(images[i], "PNG", pbaos);
            pngBytes[i] = pbaos.toByteArray();
        }

        int offset = 6 + (images.length * 16);

        // Directory Entries: 16 bytes per image
        for (int i = 0; i < images.length; i++) {
            BufferedImage img = images[i];
            int width = img.getWidth() >= 256 ? 0 : img.getWidth();
            int height = img.getHeight() >= 256 ? 0 : img.getHeight();

            baos.write(width);
            baos.write(height);
            baos.write(0); // Color palette
            baos.write(0); // Reserved
            baos.write(1); baos.write(0); // Color planes
            baos.write(32); baos.write(0); // Bits per pixel

            int size = pngBytes[i].length;
            baos.write(size & 0xFF);
            baos.write((size >> 8) & 0xFF);
            baos.write((size >> 16) & 0xFF);
            baos.write((size >> 24) & 0xFF);

            baos.write(offset & 0xFF);
            baos.write((offset >> 8) & 0xFF);
            baos.write((offset >> 16) & 0xFF);
            baos.write((offset >> 24) & 0xFF);

            offset += size;
        }

        // Image Data
        for (byte[] bytes : pngBytes) {
            baos.write(bytes);
        }

        try (FileOutputStream fos = new FileOutputStream(icoFile)) {
            baos.writeTo(fos);
        }
    }
}
