package org.ligson.chess.ui;

import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.go.GoEngine;
import org.ligson.chess.go.GoGame;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * 围棋面板：19 路，人类黑先行。提子/劫/双 pass 中国规则数子（贴目 7.5）。
 * pass 两种方式：状态条右侧"停一手"按钮或 P 键；AI 无候选点时也会 pass。
 */
public class GoPanel extends GameHostPanel {

    /** 底边最右侧的 pass 按钮（状态条自适应加宽后也不会压到它）。 */
    private final Rectangle passBtn;

    public GoPanel(App app, SessionStore store, Profile profile) {
        super(new GoGame(), profile, store, app);
        passBtn = new Rectangle(boardW() - 30 - 72, boardH() - 38, 72, 32);
    }

    private GoEngine go() {
        return (GoEngine) engine();
    }

    @Override
    protected void onPlayClick(int x, int y) {
        if (engine().currentTurn() != HUMAN) {
            notice("还没轮到你");
            return;
        }
        if (passBtn.contains(x, y)) {
            humanPass();
            return;
        }
        int[] pos = nearestIntersection(x, y);
        if (pos == null) {
            return; // 点在留白区域
        }
        GoEngine g = go();
        if (g.stoneAt(pos[0], pos[1]) != null) {
            notice("该点已有棋子");
            return;
        }
        if (!g.canPlay(pos[0], pos[1])) {
            notice("劫点 —— 先别处落子或 pass");
            return;
        }
        notice = null;
        profile.recordZone(rows(), new Stone(HUMAN, pos[0], pos[1]));
        int captured = g.play(HUMAN, pos[0], pos[1]);
        if (captured < 0) {
            notice("自杀着 —— 落子无气");
            return;
        }
        SoundManager.play("go", captured > 0 ? SoundManager.Effect.CAPTURE : SoundManager.Effect.PLACE);
        if (captured > 0) {
            notice = "提掉 " + captured + " 子!";
        }
        System.out.println("第" + g.moveCount() + "手: " + HUMAN.label()
                + "棋 (" + (pos[0] + 1) + "," + (pos[1] + 1) + ")");
        aiMove();
        repaint();
        requestFocusInWindow();
    }

    private void aiMove() {
        GoEngine g = go();
        Stone m = ai.nextMove(engine(), AI_COLOR);
        if (m != null) {
            int cap = g.play(AI_COLOR, m.row(), m.col());
            if (cap >= 0) {
                SoundManager.play("go", cap > 0 ? SoundManager.Effect.CAPTURE : SoundManager.Effect.PLACE);
                System.out.println("第" + g.moveCount() + "手: " + AI_COLOR.label()
                        + "棋 (" + (m.row() + 1) + "," + (m.col() + 1) + ")");
                if (cap > 0) {
                    notice = "白棋提 " + cap + " 子";
                }
                if (g.isOver()) {
                    finishGame();
                    return;
                }
                return;
            }
        }
        // AI pass（无候选点，或极少数选到非法点的兜底）
        g.pass(AI_COLOR);
        notice = "白棋 pass";
        if (g.isOver()) {
            finishGame();
        }
    }

    private void humanPass() {
        if (engine().currentTurn() != HUMAN) {
            notice("还没轮到你");
            return;
        }
        go().pass(HUMAN);
        SoundManager.play("go", SoundManager.Effect.PASS);
        notice = "你 pass 了";
        if (go().isOver()) {
            finishGame();
            return;
        }
        aiMove();
        repaint();
        requestFocusInWindow();
    }

    private void finishGame() {
        gameOver = true;
        double[] s = go().scored();
        StoneColor winner = s[0] > s[1] ? StoneColor.BLACK : StoneColor.WHITE;
        System.out.println(overTitle() + " (黑 " + s[0] + " / 白 " + s[1] + ")");
        recordResult(winner);
        repaint();
        requestFocusInWindow();
    }

    @Override
    protected boolean supportsPass() {
        return true;
    }

    @Override
    protected void doPass() {
        if (phase() == Phase.PLAYING) {
            humanPass();
        }
    }

    @Override
    protected void paintExtras(Graphics2D g2) {
        // 最后一手红点标记
        GoEngine.GoMove last = go().lastMove();
        if (last != null && !last.pass()) {
            int x = px(last.row(), last.col());
            int y = py(last.row(), last.col());
            g2.setColor(new Color(220, 40, 40));
            g2.fillOval(x - 4, y - 4, 8, 8);
        }
        // pass 按钮
        if (phase() == Phase.PLAYING) {
            g2.setColor(new Color(70, 50, 25, 220));
            g2.fillRoundRect(passBtn.x, passBtn.y, passBtn.width, passBtn.height, 12, 12);
            g2.setColor(new Color(200, 180, 140));
            g2.drawRoundRect(passBtn.x, passBtn.y, passBtn.width, passBtn.height, 12, 12);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("SansSerif", Font.BOLD, 13));
            String t = "停一手";
            int tw = g2.getFontMetrics().stringWidth(t);
            g2.drawString(t, passBtn.x + (passBtn.width - tw) / 2, passBtn.y + 21);
        }
    }

    @Override
    protected String[] levelSubs() {
        return new String[]{
                "贪心提子 · 会漏挡",
                "提子 > 救打吃 > 棋形",
                "蒙特卡洛演播 · 随你进化",
        };
    }

    @Override
    protected String statusText() {
        GoEngine g = go();
        if (gameOver) {
            return overTitle() + "  F3 回大厅";
        }
        if (notice != null) {
            return notice;
        }
        return "难度: " + currentLevel().label() + " · 轮到: " + engine().currentTurn().label()
                + "棋 · 提子 黑" + g.prisoners(StoneColor.BLACK) + "/白" + g.prisoners(StoneColor.WHITE)
                + "   F1 难度 / F2 悔棋 / F3 换棋种";
    }

    @Override
    protected String overTitle() {
        double[] s = go().scored();
        StoneColor winner = s[0] > s[1] ? StoneColor.BLACK : StoneColor.WHITE;
        return winner.label() + "胜 " + fmt(Math.abs(s[0] - s[1])) + " 子";
    }

    @Override
    protected String overSub() {
        return "难度: " + currentLevel().label() + " · 共 " + engine().moveCount()
                + " 手 · 中国规则贴目 " + GoEngine.KOMI;
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }
}
