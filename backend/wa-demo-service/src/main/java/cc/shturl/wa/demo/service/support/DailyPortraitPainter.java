package cc.shturl.wa.demo.service.support;

import cc.shturl.wa.common.exception.BusinessException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * 把上传的正面照画成对局立绘：暖色、椭圆半身、木框。原图不入库。
 */
public final class DailyPortraitPainter {
    public static final int WIDTH = 560;
    public static final int HEIGHT = 860;

    private DailyPortraitPainter() {
    }

    public static byte[] paint(byte[] source) {
        BufferedImage photo = read(source);
        if (photo.getWidth() < 64 || photo.getHeight() < 64) {
            throw new BusinessException("照片太小，请换一张清晰的正面照");
        }
        if (photo.getWidth() > 8000 || photo.getHeight() > 8000) {
            throw new BusinessException("照片尺寸过大");
        }
        BufferedImage canvas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = canvas.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setColor(new Color(92, 58, 28));
            pen.fillRect(0, 0, WIDTH, HEIGHT);
            pen.setColor(new Color(236, 214, 170));
            pen.fillRoundRect(22, 22, WIDTH - 44, HEIGHT - 44, 28, 28);
            BufferedImage bust = warm(centerCrop(photo, 470, 640));
            pen.setClip(new Ellipse2D.Float(45, 78, 470, 640));
            pen.drawImage(bust, 45, 78, 470, 640, null);
            pen.setClip(null);
            pen.setColor(new Color(120, 78, 36));
            pen.setStroke(new java.awt.BasicStroke(8f));
            pen.drawRoundRect(22, 22, WIDTH - 44, HEIGHT - 44, 28, 28);
        } finally {
            pen.dispose();
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(canvas, "png", out)) {
                throw new BusinessException("顾客形象生成失败");
            }
            return out.toByteArray();
        } catch (IOException ex) {
            throw new BusinessException("顾客形象生成失败");
        }
    }

    private static BufferedImage read(byte[] source) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(source));
            if (image == null) {
                throw new BusinessException("请上传 jpg 或 png 照片");
            }
            return image;
        } catch (IOException ex) {
            throw new BusinessException("请上传 jpg 或 png 照片");
        }
    }

    static BufferedImage centerCrop(BufferedImage source, int targetW, int targetH) {
        double target = targetW / (double) targetH;
        int width = source.getWidth();
        int height = source.getHeight();
        double actual = width / (double) height;
        int cropW = width;
        int cropH = height;
        if (actual > target) {
            cropW = (int) Math.round(height * target);
        } else {
            cropH = (int) Math.round(width / target);
        }
        int x = Math.max(0, (width - cropW) / 2);
        int y = Math.max(0, (height - cropH) / 5);
        if (y + cropH > height) {
            y = height - cropH;
        }
        return source.getSubimage(x, y, cropW, cropH);
    }

    static BufferedImage warm(BufferedImage source) {
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                int argb = source.getRGB(x, y);
                int r = (argb >> 16) & 0xff;
                int g = (argb >> 8) & 0xff;
                int b = argb & 0xff;
                int nr = quantize((r * 3 + 186) / 4);
                int ng = quantize((g * 3 + 150) / 4);
                int nb = quantize((b * 3 + 96) / 4);
                copy.setRGB(x, y, (nr << 16) | (ng << 8) | nb);
            }
        }
        return copy;
    }

    private static int quantize(int channel) {
        int stepped = (channel / 12) * 12;
        return Math.min(255, Math.max(0, stepped));
    }
}
