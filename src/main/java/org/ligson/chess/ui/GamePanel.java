package org.ligson.chess.ui;

import org.ligson.chess.ai.AiLevel;
import org.ligson.chess.ai.AiPlayer;
import org.ligson.chess.ai.Profile;
import org.ligson.chess.model.Board;
import org.ligson.chess.model.Stone;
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
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.io.InputStream;
import java.util.List;

/**
 * 游戏面板。
 *
 * 流程：开局前在覆盖层选难度（初级/中级/高级）-> 对局（人类黑先行）-> 终局覆盖层
 * （再来一局 / 换难度）-> 对局。
 * 每局结束把人类的下棋习惯写入 {@link Profile}（区域/轴向偏好、胜率、开局库），
 * 高级 AI 据此修正自己的评估权重——即"自动进化"。
 *
 * 操作：鼠标落子 | 终局点 再来一局/换难度 | R 再来一局 | F1 换难度 | F2 悔棋
 */
public class GamePanel extends JPanel {

    private static final int CELL = 32;      // 格子边长
    private static final int MARGIN = 50;    // 棋盘四周留白
    private static final int STONE_R = 14;   // 棋子半径

    private static final int BUTTON_W = 260;
    private static final int BUTTON_H = 56;
    private static final int BUTTON_GAP = 14;

    /** 终局覆盖层卡片尺寸与按钮内嵌 */
    private static final int CARD_W = 380;
    private static final int CARD_H = 240;
    private static final int CARD_INSET = 30;
    private static final int CARD_BTN_Y = 100;   // 相对卡片顶
    private static final int CARD_BTN_GAP = 64;

    enum Phase { CHOOSING, PLAYING }

    private final Board board = new Board();
    private final Profile profile;
    private final StoneColor humanColor = StoneColor.BLACK;
    private final StoneColor aiColor = StoneColor.WHITE;

    private AiLevel level;
    private AiPlayer ai;
    private Phase phase = Phase.CHOOSING;
    private boolean gameOver;
    private List<Stone> winLine = List.of();
    private String notice;
    private Image background;
    private final Rectangle[] buttons;
    private final Rectangle[] overButtons;
    private int hover = -1;

    public GamePanel() {
        this(new Profile());   // 默认档案 ~/.gomoku/ai-profile.properties
    }

    /** 包级构造器：测试注入临时档案，不碰用户真档案。 */
    GamePanel(Profile profile) {
        this.profile = profile;
        int size = MARGIN * 2 + (Board.SIZE - 1) * CELL;
        setPreferredSize(new Dimension(size, size));
        setBackground(new Color(0xF4, 0xE2, 0xBC));
        setFocusable(true);
        loadBackground();

        int startX = (size - BUTTON_W) / 2;
        int startY = (size - (3 * BUTTON_H + 2 * BUTTON_GAP)) / 2;
        buttons = new Rectangle[3];
        for (int i = 0; i < 3; i++) {
            buttons[i] = new Rectangle(startX, startY + i * (BUTTON_H + BUTTON_GAP), BUTTON_W, BUTTON_H);
        }

        int cardX = (size - CARD_W) / 2;
        int cardY = (size - CARD_H) / 2;
        overButtons = new Rectangle[2];
        for (int i = 0; i < 2; i++) {
            overButtons[i] = new Rectangle(cardX + CARD_INSET,
                    cardY + CARD_BTN_Y + i * CARD_BTN_GAP,
                    CARD_W - 2 * CARD_INSET, BUTTON_H - 4);
        }

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                if (phase == Phase.CHOOSING) {
                    onChooserClick(e.getX(), e.getY());
                } else if (gameOver) {
                    onOverClick(e.getX(), e.getY());
                } else {
                    onHumanClick(e.getX(), e.getY());
                }
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (phase == Phase.CHOOSING || gameOver) {
                    updateHover(e.getX(), e.getY());
                }
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_F1 -> backToChooser();
                    case KeyEvent.VK_F2 -> undo();
                    case KeyEvent.VK_R, KeyEvent.VK_ENTER -> {   // 小键盘 Enter 同报 VK_ENTER
                        if (gameOver) {
                            startGame(level);   // 终局后 R/Enter 同难度再来
                        }
                    }
                }
            }
        });
    }

    private void notice(String msg) {
        notice = msg;
        repaint();
    }

    Phase phase() {
        return phase;
    }

    boolean gameOver() {
        return gameOver;
    }

    AiLevel currentLevel() {
        return level;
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
    // 难度选择
    // ------------------------------------------------------------------

    private void onChooserClick(int x, int y) {
        for (int i = 0; i < buttons.length; i++) {
            if (buttons[i].contains(x, y)) {
                startGame(AiLevel.values()[i]);
                return;
            }
        }
    }

    private void updateHover(int x, int y) {
        Rectangle[] set = phase == Phase.CHOOSING ? buttons : overButtons;
        int h = -1;
        for (int i = 0; i < set.length; i++) {
            if (set[i].contains(x, y)) {
                h = i;
                break;
            }
        }
        if (h != hover) {
            hover = h;
            repaint();
        }
    }

    private void onOverClick(int x, int y) {
        if (overButtons[0].contains(x, y)) {
            startGame(level);          // 再来一局：同难度重开
        } else if (overButtons[1].contains(x, y)) {
            backToChooser();           // 换难度
        }
    }

    private void startGame(AiLevel level) {
        this.level = level;
        this.ai = new AiPlayer(level, profile);
        resetBoard();
        phase = Phase.PLAYING;
        repaint();
        requestFocusInWindow();
    }

    private void backToChooser() {
        phase = Phase.CHOOSING;
        resetBoard();
        repaint();
        requestFocusInWindow();
    }

    private void resetBoard() {
        while (board.removeLast() != null) {
            // 清空棋盘
        }
        gameOver = false;
        winLine = List.of();
        notice = null;
    }

    // ------------------------------------------------------------------
    // 游戏流程
    // ------------------------------------------------------------------

    private void onHumanClick(int x, int y) {
        // 终局时的点击由 mouseReleased 路由到 onOverClick，这里只管对局中
        if (board.currentTurn() != humanColor) {
            notice("还没轮到你");
            return;
        }
        int[] pos = nearestIntersection(x, y);
        if (pos == null) {
            return; // 点在留白区域
        }
        if (!board.isEmpty(pos[0], pos[1])) {
            notice("该点已有棋子");
            return;
        }
        notice = null;
        Stone placed = board.place(humanColor, pos[0], pos[1]);
        profile.recordHumanMove(board, placed);
        System.out.println("第" + board.moveCount() + "手: " + humanColor.label()
                + "棋 (" + (pos[0] + 1) + "," + (pos[1] + 1) + ")");
        if (handleWin(placed)) {
            return;
        }
        aiMove();
        repaint();
        requestFocusInWindow();
    }

    private void aiMove() {
        Stone placed = ai.nextMove(board, aiColor);
        System.out.println("第" + board.moveCount() + "手: " + aiColor.label()
                + "棋 (" + (placed.row() + 1) + "," + (placed.col() + 1) + ")");
        if (board.moveCount() == 2) {
            profile.recordOpening(board.moves().get(0), placed);
        }
        handleWin(placed);
    }

    private boolean handleWin(Stone last) {
        winLine = board.winningLine(last);
        if (!winLine.isEmpty()) {
            gameOver = true;
            System.out.println(last.color().label() + "棋胜!");
            recordResult(last.color());
            return true;
        }
        if (board.isFull()) {
            gameOver = true;
            System.out.println("平局!");
            recordResult(null);
            return true;
        }
        return false;
    }

    private void recordResult(StoneColor winner) {
        profile.recordResult(winner);
        profile.save();
    }

    /**
     * 悔棋：回退到"该人类走"的状态（最多回退两手：电脑一手 + 人类一手）。
     */
    private void undo() {
        if (phase != Phase.PLAYING || board.moves().isEmpty()) {
            return;
        }
        board.removeLast();
        // 如果退掉的不是人类那一手（比如电脑刚走完），继续退到该人类走为止
        while (!board.moves().isEmpty() && board.currentTurn() != humanColor) {
            board.removeLast();
        }
        gameOver = false;
        winLine = List.of();
        notice = null;
        repaint();
        requestFocusInWindow();
    }

    // ------------------------------------------------------------------
    // 坐标换算
    // ------------------------------------------------------------------

    /**
     * 像素坐标 -> 最近的交叉点（四舍五入即 Voronoi 映射，格内任意点都落到该交叉点），
     * 不在棋盘内返回 null。
     */
    private int[] nearestIntersection(int x, int y) {
        int col = Math.round((float) (x - MARGIN) / CELL);
        int row = Math.round((float) (y - MARGIN) / CELL);
        if (!board.inBounds(row, col)) {
            return null;
        }
        return new int[]{row, col};
    }

    private int px(int row, int col) {
        return MARGIN + col * CELL;
    }

    private int py(int row, int col) {
        return MARGIN + row * CELL;
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        if (background != null) {
            g2.drawImage(background, 0, 0, getWidth(), getHeight(), this);
        }

        drawGrid(g2);
        drawStars(g2);
        drawCoords(g2);
        drawStones(g2);
        if (phase == Phase.CHOOSING) {
            drawChooser(g2);   // 选择层覆盖全屏，状态栏此时 level 还是 null
        } else {
            if (gameOver) {
                drawOver(g2);  // 终局覆盖层：结果 + 再来一局/换难度
            }
            drawStatus(g2);
        }
        g2.dispose();
    }

    private void drawGrid(Graphics2D g2) {
        g2.setColor(Color.BLACK);
        int last = MARGIN + (Board.SIZE - 1) * CELL;
        for (int i = 0; i < Board.SIZE; i++) {
            g2.drawLine(MARGIN, py(i, 0), last, py(i, 0));
            g2.drawLine(px(0, i), MARGIN, px(0, i), last);
        }
    }

    private void drawStars(Graphics2D g2) {
        g2.setColor(Color.BLACK);
        int[] pts = {3, Board.SIZE / 2, Board.SIZE - 4};
        for (int r : pts) {
            for (int c : pts) {
                g2.fillOval(px(r, c) - 4, py(r, c) - 4, 8, 8);
            }
        }
    }

    private void drawCoords(Graphics2D g2) {
        g2.setColor(new Color(90, 60, 20));
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        for (int i = 0; i < Board.SIZE; i++) {
            g2.drawString(String.valueOf(i + 1), MARGIN - 28, py(i, 0) + 4);
            g2.drawString(String.valueOf((char) ('A' + i)), px(0, i) - 4, MARGIN - 14);
        }
    }

    private void drawStones(Graphics2D g2) {
        for (Stone s : board.moves()) {
            drawStone(g2, s, false);
        }
        if (gameOver) {
            for (Stone s : winLine) {
                drawStone(g2, s, true);
            }
        }
    }

    private void drawStone(Graphics2D g2, Stone s, boolean highlight) {
        int x = px(s.row(), s.col());
        int y = py(s.row(), s.col());
        boolean black = s.color() == StoneColor.BLACK;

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

    private void drawStatus(Graphics2D g2) {
        String text;
        Color fg = Color.WHITE;
        if (gameOver) {
            text = winLine.isEmpty() ? "平局!  F1 换难度" : winLine.get(0).color().label() + "棋胜!  F1 换难度";
        } else if (notice != null) {
            text = notice;
            fg = new Color(255, 210, 120);
        } else {
            text = "难度: " + level.label() + " · 轮到: " + board.currentTurn().label() + "棋   F1 换难度 / F2 悔棋";
        }
        g2.setColor(new Color(0, 0, 0, 140));
        g2.fillRoundRect(MARGIN - 10, getHeight() - 34, 420, 26, 12, 12);
        g2.setColor(fg);
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        g2.drawString(text, MARGIN, getHeight() - 16);
    }

    private void drawChooser(Graphics2D g2) {
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRect(0, 0, getWidth(), getHeight());

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 24));
        String title = "五子棋 · 选择难度";
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, (getWidth() - tw) / 2, buttons[0].y - 40);

        String[] subs = {
                "进攻贪心 · 会漏堵",
                "成五 > 堵五 > 棋形评分",
                "4 层搜索 · 随你进化",
        };
        String stats = "已进化 " + profile.games() + " 局 · 你的胜率 "
                + Math.round(profile.humanWinRate() * 100) + "%";

        for (int i = 0; i < buttons.length; i++) {
            Rectangle b = buttons[i];
            boolean hot = i == hover;
            g2.setColor(hot ? new Color(120, 85, 40, 235) : new Color(70, 50, 25, 235));
            g2.fillRoundRect(b.x, b.y, b.width, b.height, 16, 16);
            g2.setColor(hot ? new Color(255, 210, 120) : new Color(200, 180, 140));
            g2.drawRoundRect(b.x, b.y, b.width, b.height, 16, 16);

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 20));
            String name = AiLevel.values()[i].label();
            int nw = g2.getFontMetrics().stringWidth(name);
            g2.drawString(name, b.x + (b.width - nw) / 2, b.y + 26);

            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
            String sub = i == AiLevel.ADVANCED.ordinal() ? stats : subs[i];
            int sw = g2.getFontMetrics().stringWidth(sub);
            g2.setColor(hot ? new Color(255, 230, 190) : new Color(210, 200, 180));
            g2.drawString(sub, b.x + (b.width - sw) / 2, b.y + 44);
        }
    }

    /** 终局覆盖层：半透纱幕 + 居中卡片（结果 / 再来一局 / 换难度），连线红圈仍隐约可见。 */
    private void drawOver(Graphics2D g2) {
        g2.setColor(new Color(0, 0, 0, 120));
        g2.fillRect(0, 0, getWidth(), getHeight());

        int cardX = (getWidth() - CARD_W) / 2;
        int cardY = (getHeight() - CARD_H) / 2;
        g2.setColor(new Color(45, 33, 20, 240));
        g2.fillRoundRect(cardX, cardY, CARD_W, CARD_H, 20, 20);
        g2.setColor(new Color(200, 180, 140));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(cardX, cardY, CARD_W, CARD_H, 20, 20);

        String title = winLine.isEmpty() ? "平局" : winLine.get(0).color().label() + "棋胜!";
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 26));
        int tw = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, cardX + (CARD_W - tw) / 2, cardY + 56);

        String sub = "难度: " + level.label() + " · 共 " + board.moveCount() + " 手";
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(new Color(210, 200, 180));
        int sw = g2.getFontMetrics().stringWidth(sub);
        g2.drawString(sub, cardX + (CARD_W - sw) / 2, cardY + 80);

        String[] names = {"再来一局", "换难度"};
        String[] subs = {"同难度重开 (R)", "回选择层 (F1)"};
        for (int i = 0; i < overButtons.length; i++) {
            Rectangle b = overButtons[i];
            boolean hot = i == hover;
            g2.setColor(hot ? new Color(120, 85, 40) : new Color(70, 50, 25));
            g2.fillRoundRect(b.x, b.y, b.width, b.height, 16, 16);
            g2.setColor(hot ? new Color(255, 210, 120) : new Color(200, 180, 140));
            g2.drawRoundRect(b.x, b.y, b.width, b.height, 16, 16);

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 18));
            int nw = g2.getFontMetrics().stringWidth(names[i]);
            g2.drawString(names[i], b.x + (b.width - nw) / 2, b.y + 24);

            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
            g2.setColor(hot ? new Color(255, 230, 190) : new Color(210, 200, 180));
            int dw = g2.getFontMetrics().stringWidth(subs[i]);
            g2.drawString(subs[i], b.x + (b.width - dw) / 2, b.y + 42);
        }
    }
}