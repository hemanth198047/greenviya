package com.greenviya.photo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.greenviya.common.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageSanitizerTest {
    @Test
    void reencodesAsJpegAndLimitsSize() throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3200, 1600, BufferedImage.TYPE_INT_RGB), "png", out);
        var clean = ImageIO.read(new ByteArrayInputStream(ImageSanitizer.toCleanJpeg(out.toByteArray())));
        assertEquals(1600, clean.getWidth());
        assertEquals(800, clean.getHeight());
    }

    @Test
    void rejectsSomethingThatIsNotAnImage() {
        assertThrows(ApiException.class, () -> ImageSanitizer.toCleanJpeg("<script>".getBytes()));
    }
}
