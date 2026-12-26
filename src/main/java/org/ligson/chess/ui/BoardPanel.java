package org.ligson.chess.ui;

import org.ligson.chess.core.Game;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.model.StoneColor;

import javax.imageio.ImageIO;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.io.InputStream;

/**
 * 棋盘绘制基座：行×列网格 + 星位 + 坐标 + 棋子，以及覆盖层件（纱幕/卡片/按钮/状态条）。
 * 各棋种共用——区别在线数（五子棋 15、围棋 19、象棋 10×9）、格子大小（象棋 40）
 * 和坐标写法（围棋跳 I、象棋写汉字）。
 */
public abstract class BoardPanel extends JPanel {

    protected static final int CELL = 32;      // 默认格子边长（中国象棋覆写为 40）
    protected static final int MARGIN = 50;    // 棋盘四周留白
    protected static final int STONE_R = 14;   // 棋子半径

    protected static final int BUTTON_W = 260;
    protected static final int BUTTON_H = 56;
    protected static final int BUTTON_GAP = 14;

    /** 终局覆盖层卡片尺寸与按钮内嵌 */
    protected static final int CARD_W = 380;
    protected static final int CARD_H = 240;
    protected static final int CARD_INSET = 30;
    protected static final int CARD_BTN_Y = 100;   // 相对卡片顶
    protected static final int CARD_BTN_GAP = 64;

    /** 右上角"回大厅"按钮 */
    protected static final int LOBBY_BTN = 36;

    protected final Game game;
    private final int rows;
    private final int cols;
    private final char[] colLabels;
    private final int boardW;
    private final int boardH;
    private Image background;

    protected BoardPanel(Game game) {
        this.game = game;
        this.rows = game.boardRows();
        this.cols = game.boardCols();
        this.colLabels = columnLabels(cols, "go".equals(game.id()));
        this.boardW = MARGIN * 2 + (cols - 1) * cellSize();
        this.boardH = MARGIN + bottomMargin() + (rows - 1) * cellSize();
        setPreferredSize(new Dimension(boardW, boardH));
        setBackground(new Color(0xF4, 0xE2, 0xBC));
        setFocusable(true);
        loadBackground();
    }

    /** 格子边长；棋子大的棋种（中国象棋）覆写。 */
    protected int cellSize() {
        return CELL;
    }

    /** 底部留白；中国象棋要在棋子下沿和状态条之间再画一行中文数字坐标。 */
    protected int bottomMargin() {
        return MARGIN;
    }

    /** 列坐标字母：围棋惯例跳过 I（避免与数字 1 混淆）。 */
    private static char[] columnLabels(int lines, boolean skipI) {
        char[] labels = new char[lines];
        int letter = 'A';
        for (int i = 0; i < lines; i++) {
            labels[i] = (char) letter++;
            if (skipI && labels[i] == 'I') {
                labels[i] = (char) letter++;
            }
        }
        return labels;
    }

    /** 棋盘宽（像素，含留白）。 */
    public int boardW() {
        return boardW;
    }

    /** 棋盘高（像素，含留白）。 */
    public int boardH() {
        return boardH;
    }

    public int rows() {
        return rows;
    }

    public int cols() {
        return cols;
    }

    public Game game() {
        return game;
    }

    protected int px(int row, int col) {
        return MARGIN + col * cellSize();
    }

    protected int py(int row, int col) {
        return MARGIN + row * cellSize();
    }

    /**
     * 像素坐标 -> 最近的交叉点（四舍五入即 Voronoi 映射，格内任意点都落到该交叉点），
     * 不在棋盘内返回 null。入参是棋盘设计坐标（点击方先用 {@link #toBoard} 还原）。
     */
    protected int[] nearestIntersection(int x, int y) {
        int col = Math.round((float) (x - MARGIN) / cellSize());
        int row = Math.round((float) (y - MARGIN) / cellSize());
        if (row < 0 || row >= rows || col < 0 || col >= cols) {
            return null;
        }
        return new int[]{row, col};
    }

    // ------------------------------------------------------------------
    // 窗口缩放适配（设计坐标 <-> 组件坐标）
    // ------------------------------------------------------------------

    /** 组件坐标 -> 棋盘设计坐标（点击/悬停入口先过这里）。 */
    protected int[] toBoard(int x, int y) {
        return BoardFit.toBoard(getWidth(), getHeight(), boardW, boardH, x, y);
    }

    /** 棋盘设计坐标系下的画笔（居中 + 等比缩放），调用方 dispose。 */
    protected Graphics2D boardGraphics(Graphics g) {
        return BoardFit.graphics(g, getWidth(), getHeight(), boardW, boardH);
    }

    private void loadBackground() {
        try (InputStream in = getClass().getResourceAsStream("/assets/bg2.jpg")) {
            if (in != null) {
                background = ImageIO.read(in);
            }
        } catch (Exception ignored) {
            // 没有背景图就用纯色
        }
    }

    // ------------------------------------------------------------------
    // 绘制件
    // ------------------------------------------------------------------

    /** 木纹背景，按组件坐标铺满整个窗口（在缩放变换之前画）。 */
    protected void paintBackground(Graphics2D g2) {
        if (background != null) {
            g2.drawImage(background, 0, 0, getWidth(), getHeight(), this);
        }
    }

    /** 网格 + 星位 + 坐标（棋盘设计坐标）。 */
    protected void paintBoardBase(Graphics2D g2, GameEngine engine) {
        drawGrid(g2);
        drawStars(g2);
        drawCoords(g2);
        drawStones(g2, engine);
    }

    protected void drawGrid(Graphics2D g2) {
        g2.setColor(Color.BLACK);
        int right = px(rows - 1, cols - 1);
        int bottom = py(rows - 1, cols - 1);
        for (int i = 0; i < rows; i++) {
            g2.drawLine(MARGIN, py(i, 0), right, py(i, 0));
        }
        for (int i = 0; i < cols; i++) {
            g2.drawLine(px(0, i), MARGIN, px(0, i), bottom);
        }
    }

    protected void drawStars(Graphics2D g2) {
        g2.setColor(Color.BLACK);
        for (int[] star : game.starPoints()) {
            g2.fillOval(px(star[0], star[1]) - 4, py(star[0], star[1]) - 4, 8, 8);
        }
    }

    protected void drawCoords(Graphics2D g2) {
        g2.setColor(new Color(90, 60, 20));
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        for (int i = 0; i < rows; i++) {
            g2.drawString(String.valueOf(i + 1), MARGIN - 28, py(i, 0) + 4);
        }
        for (int i = 0; i < cols; i++) {
            g2.drawString(String.valueOf(colLabels[i]), px(0, i) - 4, MARGIN - 14);
        }
    }

    protected void drawStones(Graphics2D g2, GameEngine engine) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                StoneColor st = engine.stoneAt(r, c);
                if (st != null) {
                    drawStone(g2, r, c, st, false);
                }
            }
        }
    }

    protected void drawStone(Graphics2D g2, int row, int col, StoneColor color, boolean highlight) {
        int x = px(row, col);
        int y = py(row, col);
        boolean black = color == StoneColor.BLACK;

        g2.setColor(new Color(0, 0, 0, 60));
        g2.fillOval(x - STONE_R + 2, y - STONE_R + 2, STONE_R * 2, STONE_R * 2);

        g2.setColor(black ? new Color(30, 30, 30) : new Color(245, 245, 240));
        g2.fillOval(x - STONE_R, y - STONE_R, STONE_R * 2, STONE_R * 2);

        g2.setColor(black ? new Color(90, 90, 90) : Color.WHITE);
        g2.fillOval(x - STONE_R / 2, y - STONE_R, STONE_R / 2 + 2, STONE_R / 2 + 2);

        if (highlight) {
            g2.setColor(new Color(220, 40, 40));
            g2.drawOval(x - STONE_R + 3, y - STONE_R + 3, (STONE_R - 3) * 2, (STONE_R - 3) * 2);
        }
    }

    // ------------------------------------------------------------------
    // 覆盖层件
    // ------------------------------------------------------------------

    /** 纱幕（棋盘设计坐标；棋盘外扩一圈，窗口比棋盘大时也盖得住）。 */
    protected void drawVeil(Graphics2D g2, int alpha) {
        g2.setColor(new Color(0, 0, 0, alpha));
        g2.fillRect(-boardW, -boardH, boardW * 3, boardH * 3);
    }

    protected Rectangle cardRect() {
        return new Rectangle((boardW - CARD_W) / 2, (boardH - CARD_H) / 2, CARD_W, CARD_H);
    }

    protected void drawCard(Graphics2D g2, Rectangle card) {
        g2.setColor(new Color(45, 33, 20));   // 不透明：牌河/亮牌别透进结算卡（麻将番种明细画在卡上）
        g2.fillRoundRect(card.x, card.y, card.width, card.height, 20, 20);
        g2.setColor(new Color(200, 180, 140));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(card.x, card.y, card.width, card.height, 20, 20);
    }

    /** 覆盖层按钮（主名 + 副注）。 */
    protected void drawButton(Graphics2D g2, Rectangle b, String name, String sub, boolean hot) {
        g2.setColor(hot ? new Color(120, 85, 40) : new Color(70, 50, 25));
        g2.fillRoundRect(b.x, b.y, b.width, b.height, 16, 16);
        g2.setColor(hot ? new Color(255, 210, 120) : new Color(200, 180, 140));
        g2.drawRoundRect(b.x, b.y, b.width, b.height, 16, 16);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 18));
        int nw = g2.getFontMetrics().stringWidth(name);
        g2.drawString(name, b.x + (b.width - nw) / 2, b.y + 24);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(hot ? new Color(255, 230, 190) : new Color(210, 200, 180));
        int dw = g2.getFontMetrics().stringWidth(sub);
        g2.drawString(sub, b.x + (b.width - dw) / 2, b.y + 42);
    }

    /** 难度选择按钮（主名 + 副注，垂直居中排布）。 */
    protected void drawLevelButton(Graphics2D g2, Rectangle b, String name, String sub, boolean hot) {
        g2.setColor(hot ? new Color(120, 85, 40, 235) : new Color(70, 50, 25, 235));
        g2.fillRoundRect(b.x, b.y, b.width, b.height, 16, 16);
        g2.setColor(hot ? new Color(255, 210, 120) : new Color(200, 180, 140));
        g2.drawRoundRect(b.x, b.y, b.width, b.height, 16, 16);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        int nw = g2.getFontMetrics().stringWidth(name);
        g2.drawString(name, b.x + (b.width - nw) / 2, b.y + 26);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        int sw = g2.getFontMetrics().stringWidth(sub);
        g2.setColor(hot ? new Color(255, 230, 190) : new Color(210, 200, 180));
        g2.drawString(sub, b.x + (b.width - sw) / 2, b.y + 44);
    }

    protected int hoverIndex(Rectangle[] set, int x, int y) {
        for (int i = 0; i < set.length; i++) {
            if (set[i].contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    /** 左下角状态条（棋盘设计坐标，随窗口一起缩放）。 */
    protected void drawStatusPill(Graphics2D g2, String text, Color fg) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        // 宽度随文本自适应（围棋状态行带提子计数，比五子棋长），别溢出底边
        int w = Math.min(Math.max(420, g2.getFontMetrics().stringWidth(text) + 24),
                boardW - 2 * (MARGIN - 10));
        g2.setColor(new Color(0, 0, 0, 140));
        g2.fillRoundRect(MARGIN - 10, boardH - 34, w, 26, 12, 12);
        g2.setColor(fg);
        g2.drawString(text, MARGIN, boardH - 16);
    }

    protected Rectangle lobbyButtonRect() {
        return new Rectangle(boardW - LOBBY_BTN - 10, 10, LOBBY_BTN, LOBBY_BTN);
    }

    /** 右上角"回大厅"按钮（画一个小棋盘格）。 */
    protected void drawLobbyButton(Graphics2D g2, boolean hot) {
        Rectangle b = lobbyButtonRect();
        g2.setColor(hot ? new Color(120, 85, 40, 235) : new Color(70, 50, 25, 200));
        g2.fillRoundRect(b.x, b.y, b.width, b.height, 10, 10);
        g2.setColor(hot ? new Color(255, 210, 120) : new Color(200, 180, 140));
        g2.drawRoundRect(b.x, b.y, b.width, b.height, 10, 10);
        int step = (b.width - 12) / 3;
        int x0 = b.x + 6;
        int y0 = b.y + 6;
        for (int i = 0; i <= 3; i++) {
            g2.drawLine(x0, y0 + i * step, x0 + 3 * step, y0 + i * step);
            g2.drawLine(x0 + i * step, y0, x0 + i * step, y0 + 3 * step);
        }
    }
}