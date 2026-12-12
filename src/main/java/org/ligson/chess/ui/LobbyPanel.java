package org.ligson.chess.ui;

import org.ligson.chess.core.Game;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.List;
import java.util.Map;

/**
 * 大厅：每种棋一张卡片（名字/一句话/战绩），右侧两个按钮——
 * 新开局（作废旧存档）/ 继续（有存档时恢复进度接着玩）。
 */
public class LobbyPanel extends JPanel {

    private static final int W = 760;
    private final int designH;
    private static final int CARD_X = 60;
    private static final int CARD_W = 640;
    private static final int CARD_H = 150;
    private static final int CARD_GAP = 24;
    private static final int TOP = 150;     // 第一张卡片 Y
    private static final int BTN_W = 140;
    private static final int BTN_H = 48;
    private static final int FOOTER_GAP = 56;

    private final App app;
    private final List<Game> games;
    private final Map<String, Profile> profiles;
    private final SessionStore store;
    private final Rectangle[] newBtns;
    private final Rectangle[] contBtns;
    private SavedSession[] sessions;
    private int hover = -1;

    public LobbyPanel(App app, List<Game> games, Map<String, Profile> profiles, SessionStore store) {
        this.app = app;
        this.games = games;
        this.profiles = profiles;
        this.store = store;
        int h = TOP + games.size() * (CARD_H + CARD_GAP) + FOOTER_GAP;
        designH = h;
        setPreferredSize(new Dimension(W, h));
        setBackground(new Color(43, 32, 20));
        setFocusable(true);

        newBtns = new Rectangle[games.size()];
        contBtns = new Rectangle[games.size()];
        int contX = CARD_X + CARD_W - 20 - BTN_W;
        int newX = contX - 16 - BTN_W;
        for (int i = 0; i < games.size(); i++) {
            int cardY = TOP + i * (CARD_H + CARD_GAP);
            newBtns[i] = new Rectangle(newX, cardY + (CARD_H - BTN_H) / 2, BTN_W, BTN_H);
            contBtns[i] = new Rectangle(contX, cardY + (CARD_H - BTN_H) / 2, BTN_W, BTN_H);
        }
        sessions = new SavedSession[games.size()];
        refresh();

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                int[] p = toBoard(e.getX(), e.getY());   // 组件坐标 -> 设计坐标
                onCardClick(p[0], p[1]);
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int[] p = toBoard(e.getX(), e.getY());
                int h = buttonIndexAt(p[0], p[1]);
                if (h != hover) {
                    hover = h;
                    repaint();
                }
            }
        });
    }

    public List<Game> games() {
        return games;
    }

    /** 回大厅/进棋种前刷新"继续"按钮的存档状态。 */
    void refresh() {
        for (int i = 0; i < games.size(); i++) {
            sessions[i] = store.load(games.get(i).id());
        }
        repaint();
    }

    // ------------------------------------------------------------------
    // 点击
    // ------------------------------------------------------------------

    private void onCardClick(int x, int y) {
        int i = buttonIndexAt(x, y);
        if (i < 0) {
            return;
        }
        int card = i / 2;
        boolean isContinue = i % 2 == 1;
        String id = games.get(card).id();
        if (isContinue) {
            SavedSession s = store.load(id);
            if (s != null && s.resumable()) {
                app.enterGame(id, s);
            }
        } else {
            app.enterGame(id, null);
        }
    }

    /** 按钮序号：偶数=新开局，奇数=继续。 */
    private int buttonIndexAt(int x, int y) {
        for (int i = 0; i < games.size(); i++) {
            if (newBtns[i].contains(x, y)) {
                return i * 2;
            }
            if (contBtns[i].contains(x, y)) {
                return i * 2 + 1;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------
    // 绘制
    // ------------------------------------------------------------------

    /** 组件坐标 -> 大厅设计坐标。 */
    private int[] toBoard(int x, int y) {
        return BoardFit.toBoard(getWidth(), getHeight(), W, designH, x, y);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = BoardFit.graphics(g, getWidth(), getHeight(), W, designH);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 36));
        drawCentered(g2, "手谈", 74);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 15));
        g2.setColor(new Color(200, 180, 140));
        drawCentered(g2, "棋类对弈合集 · 选一种开局", 104);

        for (int i = 0; i < games.size(); i++) {
            paintCard(g2, i);
        }

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(new Color(160, 145, 120));
        drawCentered(g2, "对局中随时 F3 / 菜单回大厅 · 离开时可保存进度，回来接着玩", designH - 26);
        g2.dispose();
    }

    private void paintCard(Graphics2D g2, int i) {
        Game game = games.get(i);
        Profile profile = profiles.get(game.id());
        int cardY = TOP + i * (CARD_H + CARD_GAP);
        Rectangle card = new Rectangle(CARD_X, cardY, CARD_W, CARD_H);

        g2.setColor(new Color(70, 50, 25));
        g2.fillRoundRect(card.x, card.y, card.width, card.height, 16, 16);
        g2.setColor(new Color(200, 180, 140));
        g2.drawRoundRect(card.x, card.y, card.width, card.height, 16, 16);

        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 26));
        g2.drawString(game.label(), card.x + 24, card.y + 48);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g2.setColor(new Color(200, 180, 140));
        g2.drawString(game.tagline(), card.x + 24, card.y + 76);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g2.setColor(new Color(170, 160, 140));
        String stats = profile != null && profile.games() > 0
                ? "已下 " + profile.games() + " 局 · 你的胜率 "
                        + Math.round(profile.humanWinRate() * 100) + "%"
                : "还没下过 · " + game.humanSide();
        g2.drawString(stats, card.x + 24, card.y + 104);

        SavedSession s = sessions[i];
        boolean resumable = s != null && s.resumable();
        drawBtn(g2, newBtns[i], "新开局", game.humanSide(), hover == i * 2, true);
        drawBtn(g2, contBtns[i], "继续",
                resumable ? "第 " + s.tokens().size() + " 手" : "无进度",
                hover == i * 2 + 1, resumable);
    }

    private void drawBtn(Graphics2D g2, Rectangle b, String name, String sub, boolean hot, boolean enabled) {
        g2.setColor(hot && enabled ? new Color(120, 85, 40) : new Color(45, 33, 20));
        g2.fillRoundRect(b.x, b.y, b.width, b.height, 14, 14);
        g2.setColor(hot && enabled ? new Color(255, 210, 120) : new Color(150, 135, 110));
        g2.drawRoundRect(b.x, b.y, b.width, b.height, 14, 14);

        g2.setColor(enabled ? Color.WHITE : new Color(190, 180, 160));
        g2.setFont(new Font("SansSerif", Font.BOLD, 17));
        int nw = g2.getFontMetrics().stringWidth(name);
        g2.drawString(name, b.x + (b.width - nw) / 2, b.y + 21);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
        int dw = g2.getFontMetrics().stringWidth(sub);
        g2.drawString(sub, b.x + (b.width - dw) / 2, b.y + 38);
    }

    private void drawCentered(Graphics2D g2, String text, int y) {
        int w = g2.getFontMetrics().stringWidth(text);
        g2.drawString(text, (W - w) / 2, y);
    }
}