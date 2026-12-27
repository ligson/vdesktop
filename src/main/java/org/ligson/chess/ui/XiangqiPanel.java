package org.ligson.chess.ui;

import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;
import org.ligson.chess.xiangqi.XiangqiEngine;
import org.ligson.chess.xiangqi.XiangqiEngine.Move;
import org.ligson.chess.xiangqi.XiangqiEngine.Piece;
import org.ligson.chess.xiangqi.XiangqiEngine.XMove;
import org.ligson.chess.xiangqi.XiangqiGame;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

/**
 * 中国象棋面板：10 行 9 列，人类执红（StoneColor.BLACK 映射"红"）先行。
 *
 * 走法是两段式：先点自己的棋子（高亮 + 标出所有合法落点），再点目标点；
 * 点回原处取消，点自己另一枚棋子改选。
 */
public class XiangqiPanel extends GameHostPanel {

    /** 象棋格子比五子棋/围棋大一号（棋子要装下汉字）。 */
    private static final int CELL_XQ = 40;
    private static final int PIECE_R = 17;

    /** 两段式交互的选中子 {row, col}；null = 未选。 */
    private int[] selected;

    public XiangqiPanel(App app, SessionStore store, Profile profile) {
        super(new XiangqiGame(), profile, store, app);
    }

    @Override
    protected int cellSize() {
        return CELL_XQ;
    }

    /** 棋子半径 17 把底部留白吃到只剩 23px；再加 20 给中文数字坐标一行留位置。 */
    @Override
    protected int bottomMargin() {
        return MARGIN + 20;
    }

    private XiangqiEngine xiangqi() {
        return (XiangqiEngine) engine();
    }

    @Override
    protected void onGameReset() {
        selected = null;
    }

    /** StoneColor -> 棋种叫法（BLACK 在象棋里是红方）。 */
    private static String sideName(StoneColor color) {
        return color == XiangqiEngine.RED ? "红" : "黑";
    }

    // ------------------------------------------------------------------
    // 交互：两段式（选子 -> 走）
    // ------------------------------------------------------------------

    @Override
    protected void onPlayClick(int x, int y) {
        if (engine().currentTurn() != HUMAN) {
            notice("还没轮到你");
            return;
        }
        int[] pos = nearestIntersection(x, y);
        if (pos == null) {
            return;   // 点在留白区域
        }
        int r = pos[0];
        int c = pos[1];
        XiangqiEngine g = xiangqi();
        Piece p = g.pieceAt(r, c);

        if (selected != null) {
            if (selected[0] == r && selected[1] == c) {
                selected = null;            // 点原处取消
                repaint();
                return;
            }
            if (p != null && p.color() == HUMAN) {
                selected = new int[]{r, c}; // 改选自己另一枚
                repaint();
                return;
            }
            for (Move m : g.legalMoves(HUMAN)) {
                if (m.fr() == selected[0] && m.fc() == selected[1]
                        && m.tr() == r && m.tc() == c) {
                    humanMove(m);
                    return;
                }
            }
            notice("那里去不了 —— 换个子或换个点");   // 选中保留，方便换目标
            return;
        }

        if (p == null) {
            return;
        }
        if (p.color() != HUMAN) {
            notice("那是" + sideName(p.color()) + "棋的子");
            return;
        }
        selected = new int[]{r, c};
        repaint();
    }

    private void humanMove(Move m) {
        XiangqiEngine g = xiangqi();
        selected = null;
        notice = null;
        profile.recordZone(XiangqiEngine.ROWS, new Stone(HUMAN, m.tr(), m.tc()));
        g.move(m);
        SoundManager.play("xiangqi", m.captured() == null ? SoundManager.Effect.PLACE : SoundManager.Effect.CAPTURE);
        if (m.captured() != null) {
            notice = "吃掉你的" + charOf(m.captured());
        } else if (g.inCheck(m.piece().color().opposite())) {
            notice = "将军!";
        }
        if (g.isOver()) {
            finishGame();
            return;
        }
        aiMove();
        repaint();
        requestFocusInWindow();
    }

    private void aiMove() {
        XiangqiEngine g = xiangqi();
        Stone s = ai.nextMove(engine(), AI_COLOR);
        if (s == null) {
            return;   // 理论上到不了：能进 aiMove 就说明黑方还有合法着法
        }
        XMove mv = XiangqiEngine.decode(s);
        Move m = g.move(mv);
        SoundManager.play("xiangqi", m.captured() == null ? SoundManager.Effect.PLACE : SoundManager.Effect.CAPTURE);
        if (g.moveCount() == 2) {
            Move first = g.firstMove();
            profile.recordOpening(new Stone(null, first.fr(), first.fc()),
                    XiangqiEngine.encode(mv));
        }
        if (m.captured() != null) {
            notice = sideName(m.piece().color()) + "棋吃掉你的" + charOf(m.captured());
        } else if (g.inCheck(m.piece().color().opposite())) {
            notice = sideName(m.piece().color()) + "棋将军!";
        }
        if (g.isOver()) {
            finishGame();
        }
    }

    private void finishGame() {
        gameOver = true;
        selected = null;
        recordResult(xiangqi().winner());
        repaint();
        requestFocusInWindow();
    }

    // ------------------------------------------------------------------
    // 绘制：网格 / 坐标 / 棋子 / 覆盖标记
    // ------------------------------------------------------------------

    @Override
    protected void drawGrid(Graphics2D g2) {
        g2.setColor(new Color(40, 25, 10));
        // 横线：10 条通栏
        for (int i = 0; i < XiangqiEngine.ROWS; i++) {
            g2.drawLine(px(i, 0), py(i, 0), px(i, XiangqiEngine.COLS - 1), py(i, 0));
        }
        // 竖线：9 条，中间 7 条在河界断开
        int bottom = py(XiangqiEngine.ROWS - 1, 0);
        for (int c = 0; c < XiangqiEngine.COLS; c++) {
            int x = px(0, c);
            if (c == 0 || c == XiangqiEngine.COLS - 1) {
                g2.drawLine(x, py(0, 0), x, bottom);
            } else {
                g2.drawLine(x, py(0, 0), x, py(4, 0));
                g2.drawLine(x, py(5, 0), x, bottom);
            }
        }
        // 九宫斜线（上：黑宫 rows 0-2；下：红宫 rows 7-9）
        g2.drawLine(px(0, 3), py(0, 3), px(2, 5), py(2, 5));
        g2.drawLine(px(0, 5), py(0, 5), px(2, 3), py(2, 3));
        g2.drawLine(px(7, 3), py(7, 3), px(9, 5), py(9, 5));
        g2.drawLine(px(7, 5), py(7, 5), px(9, 3), py(9, 3));
        // 炮位/兵位角标
        for (int[] pt : new int[][]{{2, 1}, {2, 7}, {7, 1}, {7, 7},
                {3, 0}, {3, 2}, {3, 4}, {3, 6}, {3, 8}, {6, 0}, {6, 2}, {6, 4}, {6, 6}, {6, 8}}) {
            drawPointMark(g2, pt[0], pt[1]);
        }
        // 楚河汉界
        g2.setColor(new Color(110, 78, 36));
        g2.setFont(new Font("SansSerif", Font.BOLD, 22));
        int riverY = (py(4, 0) + py(5, 0)) / 2 + 8;
        drawCentered(g2, "楚 河", px(0, 2), riverY);
        drawCentered(g2, "汉 界", px(0, 6), riverY);
    }

    private void drawCentered(Graphics2D g2, String s, int cx, int baselineY) {
        int w = g2.getFontMetrics().stringWidth(s);
        g2.drawString(s, cx - w / 2, baselineY);
    }

    /** 炮位/兵位的小角标（边线列只画内侧一半）。 */
    private void drawPointMark(Graphics2D g2, int r, int c) {
        int x = px(r, c);
        int y = py(r, 0);
        int d = 4;
        int l = 7;
        for (int dx = -1; dx <= 1; dx += 2) {
            if ((c == 0 && dx < 0) || (c == XiangqiEngine.COLS - 1 && dx > 0)) {
                continue;
            }
            for (int dy = -1; dy <= 1; dy += 2) {
                g2.drawLine(x + dx * d, y + dy * d, x + dx * (d + l), y + dy * d);
                g2.drawLine(x + dx * d, y + dy * d, x + dx * d, y + dy * (d + l));
            }
        }
    }

    @Override
    protected void drawCoords(Graphics2D g2) {
        // 上：黑方视角 1..9（左->右）；下：红方汉字 九..一（左->右）
        g2.setColor(new Color(90, 60, 20));
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        for (int c = 0; c < XiangqiEngine.COLS; c++) {
            String top = String.valueOf(c + 1);
            drawCentered(g2, top, px(0, c), py(0, 0) - 18);   // 顶行棋子上沿 33，别蹭到
        }
        g2.setFont(new Font("Serif", Font.BOLD, 14));
        String[] cn = {"九", "八", "七", "六", "五", "四", "三", "二", "一"};
        for (int c = 0; c < XiangqiEngine.COLS; c++) {
            // 底行棋子下沿 427，状态条顶 446：数字落在两者之间
            drawCentered(g2, cn[c], px(0, c), py(XiangqiEngine.ROWS - 1, 0) + 32);
        }
    }

    @Override
    protected void drawStones(Graphics2D g2, GameEngine engine) {
        XiangqiEngine g = (XiangqiEngine) engine;
        for (int r = 0; r < XiangqiEngine.ROWS; r++) {
            for (int c = 0; c < XiangqiEngine.COLS; c++) {
                Piece p = g.pieceAt(r, c);
                if (p != null) {
                    drawPiece(g2, r, c, p);
                }
            }
        }
    }

    private void drawPiece(Graphics2D g2, int r, int c, Piece p) {
        int x = px(r, c);
        int y = py(r, 0);
        boolean red = p.color() == XiangqiEngine.RED;

        g2.setColor(new Color(0, 0, 0, 55));
        g2.fillOval(x - PIECE_R + 2, y - PIECE_R + 3, PIECE_R * 2, PIECE_R * 2);

        g2.setColor(new Color(242, 226, 192));
        g2.fillOval(x - PIECE_R, y - PIECE_R, PIECE_R * 2, PIECE_R * 2);
        g2.setColor(new Color(140, 100, 50));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawOval(x - PIECE_R, y - PIECE_R, PIECE_R * 2, PIECE_R * 2);
        g2.drawOval(x - PIECE_R + 3, y - PIECE_R + 3, (PIECE_R - 3) * 2, (PIECE_R - 3) * 2);

        g2.setFont(new Font("SansSerif", Font.BOLD, 20));
        String ch = charOf(p);
        int w = g2.getFontMetrics().stringWidth(ch);
        g2.setColor(red ? new Color(185, 30, 30) : new Color(35, 35, 35));
        g2.drawString(ch, x - w / 2, y + 7);
    }

    /** 棋子刻字：红 車馬相仕帥炮兵 / 黑 車馬象士將炮卒。 */
    private static String charOf(Piece p) {
        boolean red = p.color() == XiangqiEngine.RED;
        return switch (p.kind()) {
            case ROOK -> "車";
            case KNIGHT -> "馬";
            case BISHOP -> red ? "相" : "象";
            case ADVISOR -> red ? "仕" : "士";
            case KING -> red ? "帥" : "將";
            case CANNON -> red ? "炮" : "砲";
            case PAWN -> red ? "兵" : "卒";
        };
    }

    @Override
    protected void paintExtras(Graphics2D g2) {
        XiangqiEngine g = xiangqi();
        // 上一手起/止角标
        Move last = g.lastMove();
        if (last != null) {
            g2.setColor(new Color(200, 60, 40));
            g2.setStroke(new BasicStroke(2f));
            drawCornerMark(g2, last.fr(), last.fc());
            drawCornerMark(g2, last.tr(), last.tc());
        }
        // 选中子 + 合法落点
        if (selected != null && phase() == Phase.PLAYING && !gameOver) {
            int x = px(selected[0], selected[1]);
            int y = py(selected[0], 0);
            g2.setColor(new Color(230, 180, 40));
            g2.setStroke(new BasicStroke(2.5f));
            g2.drawOval(x - PIECE_R - 3, y - PIECE_R - 3, (PIECE_R + 3) * 2, (PIECE_R + 3) * 2);
            g2.setStroke(new BasicStroke(1f));
            for (Move m : g.legalMoves(HUMAN)) {
                if (m.fr() != selected[0] || m.fc() != selected[1]) {
                    continue;
                }
                int tx = px(m.tr(), m.tc());
                int ty = py(m.tr(), 0);
                if (m.captured() == null) {
                    g2.setColor(new Color(30, 130, 40, 200));
                    g2.fillOval(tx - 5, ty - 5, 10, 10);
                } else {
                    g2.setColor(new Color(220, 60, 40, 220));
                    g2.setStroke(new BasicStroke(2.5f));
                    g2.drawOval(tx - PIECE_R - 2, ty - PIECE_R - 2, (PIECE_R + 2) * 2, (PIECE_R + 2) * 2);
                    g2.setStroke(new BasicStroke(1f));
                }
            }
        }
    }

    /** 上一手标记：交叉点四角的小折线。 */
    private void drawCornerMark(Graphics2D g2, int r, int c) {
        int x = px(r, c);
        int y = py(r, 0);
        int d = PIECE_R + 3;
        int l = 6;
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                g2.drawLine(x + dx * d, y + dy * d, x + dx * (d - l), y + dy * d);
                g2.drawLine(x + dx * d, y + dy * d, x + dx * d, y + dy * (d - l));
            }
        }
    }

    // ------------------------------------------------------------------
    // 文案
    // ------------------------------------------------------------------

    @Override
    protected String[] levelSubs() {
        return new String[]{
                "贪吃 + 手气 · 会送吃",
                "子力 + 位置 · 会救根",
                "3 层搜索 · 随你进化",
        };
    }

    @Override
    protected String statusText() {
        XiangqiEngine g = xiangqi();
        if (gameOver) {
            return overTitle() + "  F3 回大厅";
        }
        if (notice != null) {
            return notice;
        }
        return "难度: " + currentLevel().label() + " · 轮到: " + sideName(engine().currentTurn()) + "棋"
                + " · 吃子 红" + g.prisoners(XiangqiEngine.RED) + "/黑" + g.prisoners(XiangqiEngine.BLACKSIDE);
    }

    @Override
    protected String overTitle() {
        XiangqiEngine g = xiangqi();
        return sideName(g.winner()) + "胜" + (g.inCheck(g.winner().opposite()) ? " · 将死" : " · 困毙");
    }

    @Override
    protected String overSub() {
        return "难度: " + currentLevel().label() + " · 共 " + engine().moveCount()
                + " 手 · 点棋子再点目标点走棋";
    }
}
