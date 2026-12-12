package org.ligson.chess.ui;

import java.awt.Graphics;
import java.awt.Graphics2D;

/**
 * "设计坐标 &lt;-&gt; 组件坐标"的等比缩放适配：窗口拉多大，棋盘就铺多大。
 *
 * 画法：绘制时把 Graphics2D translate+scale 进棋盘设计坐标系，所有画法和
 * 命中判断（Rectangle、px/py、nearestIntersection）都只认设计坐标不变；
 * 点击/悬停时用 {@link #toBoard} 把组件坐标还原回设计坐标。
 * 组件还没尺寸（无头测试直接 dispatchEvent）时按 1:1 恒等映射。
 */
public final class BoardFit {

    private static final double MIN_SCALE = 0.2;

    private BoardFit() {
    }

    /** 缩放比：设计坐标系整体缩到组件内（取两边更紧的那个）。 */
    public static double scale(int compW, int compH, int designW, int designH) {
        if (compW <= 0 || compH <= 0 || designW <= 0 || designH <= 0) {
            return 1.0;
        }
        return Math.max(MIN_SCALE,
                Math.min((double) compW / designW, (double) compH / designH));
    }

    public static double offsetX(int compW, int designW, double s) {
        return compW <= 0 || designW <= 0 || s <= 0 ? 0 : (compW - designW * s) / 2.0;
    }

    public static double offsetY(int compH, int designH, double s) {
        return compH <= 0 || designH <= 0 || s <= 0 ? 0 : (compH - designH * s) / 2.0;
    }

    /** 棋盘设计坐标系下的 Graphics2D（居中 + 等比缩放）。调用方负责 dispose。 */
    public static Graphics2D graphics(Graphics g, int compW, int compH, int designW, int designH) {
        Graphics2D g2 = (Graphics2D) g.create();
        double s = scale(compW, compH, designW, designH);
        g2.translate(offsetX(compW, designW, s), offsetY(compH, designH, s));
        g2.scale(s, s);
        return g2;
    }

    /** 点击/悬停坐标（组件系）-&gt; 棋盘设计坐标。 */
    public static int[] toBoard(int compW, int compH, int designW, int designH, int x, int y) {
        double s = scale(compW, compH, designW, designH);
        int bx = (int) Math.round((x - offsetX(compW, designW, s)) / s);
        int by = (int) Math.round((y - offsetY(compH, designH, s)) / s);
        return new int[]{bx, by};
    }
}