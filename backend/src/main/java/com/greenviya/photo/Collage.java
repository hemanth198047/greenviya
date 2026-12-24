package com.greenviya.photo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Places up to four cleaned photos side by side, so one model call can see them all. */
public final class Collage {
    private static final int HEIGHT = 768;

    private Collage() {}

    public static byte[] of(List<byte[]> jpegs) throws IOException {
        if (jpegs.size() == 1) return jpegs.getFirst();
        List<BufferedImage> images = new ArrayList<>();
        int width = 0;
        for (byte[] jpeg : jpegs) {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
            images.add(image);
            width += Math.max(1, image.getWidth() * HEIGHT / image.getHeight());
        }
        BufferedImage canvas = new BufferedImage(width, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, HEIGHT);
        int x = 0;
        for (BufferedImage image : images) {
            int w = Math.max(1, image.getWidth() * HEIGHT / image.getHeight());
            g.drawImage(image, x, 0, w, HEIGHT, null);
            x += w;
        }
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(canvas, "jpg", out);
        return out.toByteArray();
    }
}
