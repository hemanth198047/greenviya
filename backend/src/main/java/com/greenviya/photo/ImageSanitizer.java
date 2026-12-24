package com.greenviya.photo;

import com.greenviya.common.ApiException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Decodes and re-encodes uploads as JPEG. This rejects non-images and drops all metadata, including
 * GPS position. Clients are expected to apply EXIF orientation before uploading.
 */
public final class ImageSanitizer {
    private static final long MAX_PIXELS = 40_000_000L;
    private static final int MAX_EDGE = 1600;

    private ImageSanitizer() {}

    public static byte[] toCleanJpeg(byte[] input) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw ApiException.bad("Upload a JPEG or PNG image");
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase();
                if (!format.equals("jpeg") && !format.equals("png")) throw ApiException.bad("Upload a JPEG or PNG image");
                reader.setInput(in);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw ApiException.bad("The image is too large");
                }
                BufferedImage source = reader.read(0);
                double scale = Math.min(1.0, (double) MAX_EDGE / Math.max(source.getWidth(), source.getHeight()));
                int w = Math.max(1, (int) (source.getWidth() * scale));
                int h = Math.max(1, (int) (source.getHeight() * scale));
                BufferedImage target = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = target.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(source, 0, 0, w, h, Color.WHITE, null);
                g.dispose();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(target, "jpg", out);
                return out.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw ApiException.bad("The image could not be read");
        }
    }
}
