import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Random;

/**
 * 手谈 app 图标生成器。
 *
 * 设计空间 1024x1024：木纹圆角方底 + 棋盘格线 + 黑白双子对角咬合 + 朱印「手」。
 * 矢量绘制按目标尺寸缩放渲染（不是缩小位图），小尺寸也清晰。
 *
 * 输出：
 *   <out>/shoutan.iconset/     macOS iconutil 源（目录名必须以 .iconset 结尾，否则 iconutil 报 Invalid Iconset）
 *   <out>/ico/icon-*.png       Windows .ico 源
 *   <out>/preview.png          512 预览
 *
 * 用法:
 *   javac -d /tmp/icongen tools/IconGen.java && java -cp /tmp/icongen IconGen icons
 */
public class IconGen {

    /** iconset 的基础尺寸（@2x 自动翻倍补齐 1024） */
    static final int[] ICONSET_BASE = {16, 32, 128, 256, 512};
    /** .ico 内嵌尺寸 */
    static final int[] ICO = {16, 24, 32, 48, 64, 128, 256};

    public static void main(String[] args) throws IOException {
        File out = new File(args.length > 0 ? args[0] : "icons");
        File iconset = new File(out, "shoutan.iconset");
        File icoDir = new File(out, "ico");
        iconset.mkdirs();
        icoDir.mkdirs();

        for (int b : ICONSET_BASE) {
            write(render(b), new File(iconset, "icon_" + b + "x" + b + ".png"));
            write(render(b * 2), new File(iconset, "icon_" + b + "x" + b + "@2x.png"));
        }
        for (int sz : ICO) {
            write(render(sz), new File(icoDir, "icon-" + sz + ".png"));
        }
        write(render(512), new File(out, "preview.png"));
        System.out.println("done -> " + out.getAbsolutePath());
    }

    static void write(BufferedImage img, File f) throws IOException {
        ImageIO.write(img, "png", f);
    }

    static BufferedImage render(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(size / 1024.0, size / 1024.0);   // 以下全部用 1024 设计坐标

        // ---- 圆角方底 ----
        RoundRectangle2D bg = new RoundRectangle2D.Double(48, 48, 928, 928, 220, 220);
        g.setClip(bg);

        // 木纹底色（上浅下深）
        g.setPaint(new GradientPaint(0, 48, new Color(0xE6BC82), 0, 976, new Color(0xC4905A)));
        g.fill(bg);

        // 木纹：确定性波状曲线，深淡相间
        Random rnd = new Random(42);
        for (int i = 0; i < 15; i++) {
            double y = 70 + i * 62 + rnd.nextInt(18);
            boolean dark = i % 2 == 0;
            g.setStroke(new BasicStroke(2.5f + rnd.nextFloat() * 4f));
            g.setColor(dark ? new Color(0x8A, 0x5A, 0x2B, 26) : new Color(0xF2, 0xD2, 0x9E, 30));
            double amp = 6 + rnd.nextDouble() * 10;
            Path2D grain = new Path2D.Double();
            grain.moveTo(20, y);
            grain.curveTo(300, y - amp, 620, y + amp, 1004, y - amp * 0.4);
            g.draw(grain);
        }

        // 顶部一层薄光，增加体积感
        g.setPaint(new GradientPaint(0, 48, new Color(255, 255, 255, 34), 0, 560, new Color(255, 255, 255, 0)));
        g.fill(bg);

        // ---- 棋盘格线 ----
        g.setStroke(new BasicStroke(3.5f));
        g.setColor(new Color(0x5F, 0x44, 0x23, 80));
        for (int i = 128; i <= 896; i += 96) {
            g.draw(new Line2D.Double(i, 128, i, 896));
            g.draw(new Line2D.Double(128, i, 896, i));
        }
        // 星位
        g.setColor(new Color(0x5F, 0x44, 0x23, 130));
        for (int[] p : new int[][]{{128, 128}, {896, 128}, {128, 896}, {896, 896}, {512, 512}}) {
            g.fill(new Ellipse2D.Double(p[0] - 9, p[1] - 9, 18, 18));
        }

        // ---- 黑白双子（对角咬合，白在上） ----
        drawStone(g, 392, 392, 205, false);
        drawStone(g, 632, 632, 205, true);

        // ---- 朱印「手」 ----
        drawSeal(g);

        // ---- 底边描线，让图标在浅色背景上也有轮廓 ----
        g.setClip(null);
        g.setStroke(new BasicStroke(5f));
        g.setColor(new Color(0x7A, 0x52, 0x28, 140));
        g.draw(bg);

        g.dispose();
        return img;
    }

    static void drawStone(Graphics2D g, double cx, double cy, double r, boolean white) {
        // 投影：偏心径向渐变，石子盖住大部分，只露一圈软影
        float sx = (float) cx, sy = (float) (cy + r * 0.14), sr = (float) (r * 1.3);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(sx, sy), sr,
                new float[]{0.78f, 1f},
                new Color[]{new Color(0, 0, 0, 120), new Color(0, 0, 0, 0)}));
        g.fill(new Ellipse2D.Float(sx - sr, sy - sr, sr * 2, sr * 2));

        // 石体：左上受光的径向渐变
        float gx = (float) (cx - r * 0.38), gy = (float) (cy - r * 0.42);
        Color[] cols = white
                ? new Color[]{new Color(0xFF, 0xFF, 0xFF), new Color(0xF4, 0xF1, 0xEA), new Color(0xC9, 0xC2, 0xB2)}
                : new Color[]{new Color(0x8E, 0x8E, 0x8E), new Color(0x32, 0x32, 0x32), new Color(0x0D, 0x0D, 0x0D)};
        float[] fr = white ? new float[]{0f, 0.55f, 1f} : new float[]{0f, 0.45f, 1f};
        g.setPaint(new RadialGradientPaint(new Point2D.Float(gx, gy), (float) (r * 1.55), fr, cols));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));

        // 白子加一圈浅边，避免和背景糊在一起
        if (white) {
            g.setStroke(new BasicStroke((float) (r * 0.05f)));
            g.setColor(new Color(0xB7, 0xAF, 0x9E, 170));
            g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        }

        // 高光
        float hx = (float) (cx - r * 0.42), hy = (float) (cy - r * 0.48), hr = (float) (r * 0.55);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(hx, hy), hr,
                new float[]{0f, 1f},
                new Color[]{new Color(255, 255, 255, white ? 175 : 125), new Color(255, 255, 255, 0)}));
        g.fill(new Ellipse2D.Float(hx - hr, hy - hr, hr * 2, hr * 2));
    }

    static void drawSeal(Graphics2D g) {
        double x = 770, y = 770, s = 150;
        g.setColor(new Color(0xB4, 0x3A, 0x2E, 235));
        g.fill(new RoundRectangle2D.Double(x, y, s, s, 34, 34));
        g.setStroke(new BasicStroke(4.5f));
        g.setColor(new Color(255, 255, 255, 95));
        g.draw(new RoundRectangle2D.Double(x + 11, y + 11, s - 22, s - 22, 24, 24));

        // 「手」字：挑一个能显示 CJK 的系统字体
        char ch = '手';
        Font f = null;
        for (String name : new String[]{"PingFang SC", "Hiragino Sans GB", "STHeiti", "SansSerif"}) {
            Font cand = new Font(name, Font.PLAIN, 104);
            if (cand.getFamily().startsWith(name.split(" ")[0]) && cand.canDisplay(ch)
                    || name.equals("SansSerif")) {
                f = cand;
                break;
            }
        }
        if (f == null) f = new Font("SansSerif", Font.PLAIN, 104);
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        double tw = fm.charWidth(ch);
        double cx = x + s / 2, cy = y + s / 2;
        g.setColor(new Color(0xF8, 0xF0, 0xE3));
        g.drawString(String.valueOf(ch), (float) (cx - tw / 2),
                (float) (cy + (fm.getAscent() - fm.getDescent()) / 2.0));
    }
}