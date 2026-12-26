package org.ligson.chess.ui;

import org.ligson.chess.mahjong.Tile;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/**
 * 麻将牌面绘制件（纯代码，无图片资源）：象牙牌面 + 底沿厚度，
 * 筒画圈点、索画竹节、万画汉字、字牌画字/白框，null 牌 = 背面（墨绿）。
 *
 * 所有坐标是棋盘设计坐标；选中态由调用方抬高 y + 金边。
 */
public final class TileSprite {

    /** 牌面宽高比（宽/高）。布局用。 */
    public static final double RATIO = 0.74;

    private static final Color IVORY_TOP = new Color(0xFB, 0xF8, 0xEF);
    private static final Color IVORY_BOT = new Color(0xEC, 0xE4, 0xCE);
    private static final Color SLAB = new Color(0xC9, 0xBD, 0x9E);       // 底沿
    private static final Color EDGE = new Color(0xD5, 0xCB, 0xB0);       // 面内描边
    private static final Color BACK = new Color(0x2F, 0x6E, 0x4F);       // 背面
    private static final Color BACK_IN = new Color(0x3D, 0x82, 0x60);
    private static final Color GOLD = new Color(0xC9, 0xA2, 0x27);

    private static final Color INK = new Color(0x25, 0x2A, 0x33);        // 黑字
    private static final Color WIND = new Color(0x1F, 0x4E, 0x79);       // 风牌蓝
    private static final Color RED = new Color(0xB3, 0x31, 0x2E);
    private static final Color GREEN = new Color(0x1E, 0x6E, 0x46);
    private static final Color BLUE = new Color(0x1D, 0x4E, 0x89);

    private static final String[] CN_NUM = {"一", "二", "三", "四", "五", "六", "七", "八", "九"};
    private static final String[] HONOR_GLYPH = {"東", "南", "西", "北", "中", "發", null}; // null=白

    private TileSprite() {
    }

    /**
     * 画一张牌。(x, y) 左上，w×h 含底沿。tile null = 背面。
     */
    public static void draw(Graphics2D g2, double x, double y, double w, double h,
                            Tile tile, boolean selected) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        double rim = h * 0.10;                 // 底沿厚度
        double faceH = h - rim;
        int arc = (int) (w * 0.20);

        // 底沿（整牌暗色，面压在上面露出下沿）
        g.setColor(SLAB);
        g.fillRoundRect((int) x, (int) y, (int) w, (int) h, arc, arc);

        if (tile == null) {                    // 背面
            g.setColor(BACK);
            g.fillRoundRect((int) x, (int) y, (int) w, (int) faceH, arc, arc);
            g.setColor(BACK_IN);
            g.setStroke(new BasicStroke(1.2f));
            double p = w * 0.12;
            g.drawRoundRect((int) (x + p), (int) (y + p), (int) (w - 2 * p),
                    (int) (faceH - 2 * p), arc, arc);
        } else {                               // 牌面
            g.setPaint(new GradientPaint((float) x, (float) y, IVORY_TOP,
                    (float) x, (float) (y + faceH), IVORY_BOT));
            g.fillRoundRect((int) x, (int) y, (int) w, (int) faceH, arc, arc);
            g.setColor(EDGE);
            g.setStroke(new BasicStroke(1f));
            double p = w * 0.05;
            g.drawRoundRect((int) (x + p), (int) (y + p), (int) (w - 2 * p),
                    (int) (faceH - 2 * p), arc, arc);
            face(g, tile, x, y, w, faceH);
        }

        if (selected) {
            g.setColor(GOLD);
            g.setStroke(new BasicStroke(2.4f));
            g.drawRoundRect((int) x + 1, (int) y + 1, (int) w - 2, (int) h - 2, arc, arc);
        }
        g.dispose();
    }

    // ------------------------------------------------------------------
    // 牌面内容
    // ------------------------------------------------------------------

    private static void face(Graphics2D g, Tile tile, double x, double y, double w, double h) {
        int id = tile.id();
        if (id < 27) {
            int suit = id / 9;                 // 0 万 1 筒 2 索
            int rank = id % 9 + 1;
            switch (suit) {
                case 0 -> man(g, x, y, w, h, rank);
                case 1 -> pin(g, x, y, w, h, rank);
                default -> sou(g, x, y, w, h, rank);
            }
        } else {
            honor(g, x, y, w, h, id - 27);
        }
    }

    /** 万：上汉字数字（黑）下萬（红）。 */
    private static void man(Graphics2D g, double x, double y, double w, double h, int rank) {
        int fs = (int) (h * 0.38);
        g.setFont(new Font(Font.SERIF, Font.BOLD, fs));
        g.setColor(INK);
        center(g, CN_NUM[rank - 1], x + w / 2, y + h * 0.30, fs);
        g.setColor(RED);
        center(g, "萬", x + w / 2, y + h * 0.74, fs);
    }

    /** 字牌：風 BLUE / 中 RED / 發 GREEN / 白蓝框。 */
    private static void honor(Graphics2D g, double x, double y, double w, double h, int honor) {
        if (honor == 6) {                      // 白板：蓝框
            g.setColor(BLUE);
            g.setStroke(new BasicStroke((float) (w * 0.06)));
            double p = w * 0.20;
            g.drawRoundRect((int) (x + p), (int) (y + h * 0.12),
                    (int) (w - 2 * p), (int) (h * 0.76), (int) (w * 0.12), (int) (w * 0.12));
            return;
        }
        int fs = (int) (h * 0.52);
        g.setFont(new Font(Font.SERIF, Font.BOLD, fs));
        g.setColor(honor < 4 ? WIND : (honor == 4 ? RED : GREEN));
        center(g, HONOR_GLYPH[honor], x + w / 2, y + h * 0.54, fs);
    }

    // ------------------------------------------------------------------
    // 筒：圈点
    // ------------------------------------------------------------------

    private static final double[][][] PIN_POS = {
            {{0.50, 0.50}},
            {{0.50, 0.30}, {0.50, 0.72}},
            {{0.28, 0.24}, {0.50, 0.51}, {0.72, 0.78}},
            {{0.32, 0.29}, {0.68, 0.29}, {0.32, 0.73}, {0.68, 0.73}},
            {{0.28, 0.25}, {0.72, 0.25}, {0.50, 0.51}, {0.28, 0.77}, {0.72, 0.77}},
            {{0.34, 0.25}, {0.66, 0.25}, {0.34, 0.51}, {0.66, 0.51}, {0.34, 0.77}, {0.66, 0.77}},
            {{0.24, 0.19}, {0.50, 0.27}, {0.76, 0.35}, {0.34, 0.64}, {0.66, 0.64},
                    {0.34, 0.85}, {0.66, 0.85}},
            {{0.34, 0.19}, {0.66, 0.19}, {0.34, 0.40}, {0.66, 0.40},
                    {0.34, 0.61}, {0.66, 0.61}, {0.34, 0.82}, {0.66, 0.82}},
            {{0.27, 0.23}, {0.50, 0.23}, {0.73, 0.23}, {0.27, 0.51}, {0.50, 0.51},
                    {0.73, 0.51}, {0.27, 0.79}, {0.50, 0.79}, {0.73, 0.79}},
    };

    private static final Color[][] PIN_COLORS = {
            {RED},
            {BLUE, BLUE},
            {BLUE, RED, GREEN},
            {BLUE, GREEN, GREEN, BLUE},
            {BLUE, GREEN, RED, GREEN, BLUE},
            {GREEN, GREEN, RED, RED, RED, RED},
            {GREEN, GREEN, GREEN, RED, RED, BLUE, BLUE},
            {BLUE, BLUE, BLUE, BLUE, BLUE, BLUE, BLUE, BLUE},
            {RED, RED, RED, GREEN, GREEN, GREEN, BLUE, BLUE, BLUE},
    };

    private static void pin(Graphics2D g, double x, double y, double w, double h, int rank) {
        double r = w * (rank == 1 ? 0.26 : rank <= 5 ? 0.135 : 0.105);
        Color[] cols = PIN_COLORS[rank - 1];
        double[][] pos = PIN_POS[rank - 1];
        for (int i = 0; i < pos.length; i++) {
            double cx = x + pos[i][0] * w;
            double cy = y + h * (0.06 + pos[i][1] * 0.88);
            Color c = cols[i];
            g.setColor(c);
            g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(cx - r * 0.58, cy - r * 0.58, r * 1.16, r * 1.16));
            g.setColor(c);
            g.fill(new Ellipse2D.Double(cx - r * 0.30, cy - r * 0.30, r * 0.60, r * 0.60));
        }
    }

    // ------------------------------------------------------------------
    // 索：竹节（1 索画鸟）
    // ------------------------------------------------------------------

    private static final double[][][] SOU_POS = {
            null,                                              // 1: 鸟
            {{0.50, 0.28}, {0.50, 0.72}},
            {{0.50, 0.24}, {0.32, 0.74}, {0.68, 0.74}},
            {{0.34, 0.27}, {0.66, 0.27}, {0.34, 0.73}, {0.66, 0.73}},
            {{0.30, 0.24}, {0.70, 0.24}, {0.50, 0.50}, {0.30, 0.76}, {0.70, 0.76}},
            {{0.30, 0.26}, {0.50, 0.26}, {0.70, 0.26}, {0.30, 0.74}, {0.50, 0.74}, {0.70, 0.74}},
            {{0.50, 0.20}, {0.30, 0.52}, {0.50, 0.52}, {0.70, 0.52},
                    {0.30, 0.82}, {0.50, 0.82}, {0.70, 0.82}},
            {{0.30, 0.22}, {0.50, 0.22}, {0.70, 0.22}, {0.30, 0.50}, {0.70, 0.50},
                    {0.30, 0.78}, {0.50, 0.78}, {0.70, 0.78}},
            {{0.28, 0.22}, {0.50, 0.22}, {0.72, 0.22}, {0.28, 0.50}, {0.50, 0.50},
                    {0.72, 0.50}, {0.28, 0.78}, {0.50, 0.78}, {0.72, 0.78}},
    };

    private static final Color[][] SOU_COLORS = {
            null,
            {GREEN, BLUE},
            {GREEN, GREEN, GREEN},
            {GREEN, GREEN, BLUE, BLUE},
            {GREEN, GREEN, RED, BLUE, BLUE},
            {GREEN, GREEN, GREEN, BLUE, BLUE, BLUE},
            {RED, GREEN, GREEN, GREEN, BLUE, BLUE, BLUE},
            {GREEN, GREEN, GREEN, BLUE, BLUE, GREEN, GREEN, GREEN},
            {GREEN, GREEN, GREEN, RED, RED, RED, BLUE, BLUE, BLUE},
    };

    private static void sou(Graphics2D g, double x, double y, double w, double h, int rank) {
        if (rank == 1) {
            bird(g, x, y, w, h);
            return;
        }
        double[][] pos = SOU_POS[rank - 1];
        Color[] cols = SOU_COLORS[rank - 1];
        double sh = h * (rank >= 7 ? 0.20 : 0.24);
        for (int i = 0; i < pos.length; i++) {
            double cx = x + pos[i][0] * w;
            double cy = y + h * (0.06 + pos[i][1] * 0.88);
            stick(g, cx, cy, w * 0.13, sh, cols[i]);
        }
    }

    /** 一根竹节：圆角短棒 + 两道节纹。 */
    private static void stick(Graphics2D g, double cx, double cy, double sw, double sh, Color c) {
        g.setColor(c);
        g.fillRoundRect((int) (cx - sw / 2), (int) (cy - sh / 2),
                (int) sw, (int) sh, (int) sw, (int) sw);
        g.setColor(new Color(255, 255, 255, 130));
        g.setStroke(new BasicStroke(1f));
        g.drawLine((int) (cx - sw / 2) + 1, (int) (cy - sh / 6), (int) (cx + sw / 2) - 1, (int) (cy - sh / 6));
        g.drawLine((int) (cx - sw / 2) + 1, (int) (cy + sh / 6), (int) (cx + sw / 2) - 1, (int) (cy + sh / 6));
    }

    /** 1 索的鸟：绿身红翅 + 喙。 */
    private static void bird(Graphics2D g, double x, double y, double w, double h) {
        double cx = x + w * 0.50;
        double cy = y + h * 0.52;
        // 尾羽
        g.setColor(GREEN);
        Path2D tail = new Path2D.Double();
        tail.moveTo(cx - w * 0.06, cy + h * 0.10);
        tail.lineTo(cx - w * 0.34, cy + h * 0.34);
        tail.lineTo(cx - w * 0.02, cy + h * 0.24);
        tail.closePath();
        g.fill(tail);
        // 身
        g.fill(new Ellipse2D.Double(cx - w * 0.20, cy - h * 0.14, w * 0.40, h * 0.38));
        // 头
        g.fill(new Ellipse2D.Double(cx + w * 0.02, cy - h * 0.34, w * 0.26, h * 0.26));
        // 喙
        g.setColor(RED);
        Path2D beak = new Path2D.Double();
        beak.moveTo(cx + w * 0.26, cy - h * 0.26);
        beak.lineTo(cx + w * 0.44, cy - h * 0.20);
        beak.lineTo(cx + w * 0.26, cy - h * 0.14);
        beak.closePath();
        g.fill(beak);
        // 翅
        g.setColor(new Color(0x17, 0x55, 0x36));
        g.fill(new Ellipse2D.Double(cx - w * 0.14, cy - h * 0.04, w * 0.26, h * 0.22));
        // 眼
        g.setColor(WHITEISH);
        g.fill(new Ellipse2D.Double(cx + w * 0.15, cy - h * 0.28, w * 0.07, h * 0.07));
    }

    private static final Color WHITEISH = new Color(0xF5, 0xF2, 0xE8);

    private static void center(Graphics2D g, String s, double cx, double cy, int fs) {
        int sw = g.getFontMetrics().stringWidth(s);
        g.drawString(s, (float) (cx - sw / 2.0), (float) cy);
    }
}