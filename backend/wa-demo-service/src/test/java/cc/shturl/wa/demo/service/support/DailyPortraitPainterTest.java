package cc.shturl.wa.demo.service.support;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DailyPortraitPainterTest {
    @Test
    void paintsAPortraitCardFromAPhoto() throws Exception {
        BufferedImage photo = new BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < photo.getHeight(); y++) {
            for (int x = 0; x < photo.getWidth(); x++) {
                photo.setRGB(x, y, new Color(40 + x % 80, 30, 20).getRGB());
            }
        }
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        ImageIO.write(photo, "png", raw);

        byte[] painted = DailyPortraitPainter.paint(raw.toByteArray());
        BufferedImage result = ImageIO.read(new ByteArrayInputStream(painted));

        assertNotNull(result);
        assertEquals(DailyPortraitPainter.WIDTH, result.getWidth());
        assertEquals(DailyPortraitPainter.HEIGHT, result.getHeight());
    }
}
