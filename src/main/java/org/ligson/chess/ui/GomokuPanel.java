package org.ligson.chess.ui;

import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.gomoku.GomokuEngine;
import org.ligson.chess.gomoku.GomokuGame;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.awt.Graphics2D;
import java.util.List;

/**
 * 五子棋面板：15 路，人类黑先行，连五即胜。
 * 人类每手写入 {@link Profile}（区域/轴向/开局库/战绩），高级 AI 据此进化。
 */
public class GomokuPanel extends GameHostPanel {

    private List<Stone> winLine = List.of();

    public GomokuPanel(App app, SessionStore store, Profile profile) {
        super(new GomokuGame(), profile, store, app);
    }

    private GomokuEngine board() {
        return (GomokuEngine) engine();
    }

    @Override
    protected void onPlayClick(int x, int y) {
        if (engine().currentTurn() != HUMAN) {
            notice("还没轮到你");
            return;
        }
        int[] pos = nearestIntersection(x, y);
        if (pos == null) {
            return; // 点在留白区域
        }
        if (!engine().isEmpty(pos[0], pos[1])) {
            notice("该点已有棋子");
            return;
        }
        notice = null;
        Stone placed = board().place(HUMAN, pos[0], pos[1]);
        SoundManager.play("gomoku", SoundManager.Effect.PLACE);
        profile.recordHumanMove(board(), placed);
        System.out.println("第" + engine().moveCount() + "手: " + HUMAN.label()
                + "棋 (" + (pos[0] + 1) + "," + (pos[1] + 1) + ")");
        if (handleWin(placed)) {
            return;
        }
        aiMove();
        repaint();
        requestFocusInWindow();
    }

    private void aiMove() {
        Stone chosen = ai.nextMove(engine(), AI_COLOR);
        if (chosen == null) {
            return; // 五子棋不会 pass，防御
        }
        // AI 只选不落，候选点颜色是 null —— 宿主补上颜色再落（历史/胜负判定要用）
        Stone placed = new Stone(AI_COLOR, chosen.row(), chosen.col());
        board().place(AI_COLOR, placed.row(), placed.col());
        SoundManager.play("gomoku", SoundManager.Effect.PLACE);
        System.out.println("第" + engine().moveCount() + "手: " + AI_COLOR.label()
                + "棋 (" + (placed.row() + 1) + "," + (placed.col() + 1) + ")");
        if (engine().moveCount() == 2) {
            profile.recordOpening(board().moves().get(0), placed);
        }
        handleWin(placed);
    }

    private boolean handleWin(Stone last) {
        winLine = board().winningLine(last);
        if (!winLine.isEmpty()) {
            gameOver = true;
            SoundManager.play("gomoku", SoundManager.Effect.WIN);
            System.out.println(last.color().label() + "棋胜!");
            recordResult(last.color());
            return true;
        }
        if (board().isFull()) {
            gameOver = true;
            SoundManager.play("gomoku", SoundManager.Effect.WIN);
            System.out.println("平局!");
            recordResult(null);
            return true;
        }
        return false;
    }

    @Override
    protected void onGameReset() {
        winLine = List.of();
    }

    @Override
    protected void paintExtras(Graphics2D g2) {
        if (gameOver) {
            for (Stone s : winLine) {
                drawStone(g2, s.row(), s.col(), s.color(), true);
            }
        }
    }

    @Override
    protected String[] levelSubs() {
        return new String[]{
                "进攻贪心 · 会漏堵",
                "成五 > 堵五 > 棋形评分",
                "4 层搜索 · 随你进化",
        };
    }

    @Override
    protected String statusText() {
        if (gameOver) {
            return winLine.isEmpty() ? "平局!  F3 回大厅" : winLine.get(0).color().label() + "棋胜!  F3 回大厅";
        }
        if (notice != null) {
            return notice;
        }
        return "难度: " + currentLevel().label() + " · 轮到: " + engine().currentTurn().label()
                + "棋   F1 换难度 / F2 悔棋 / F3 换棋种";
    }

    @Override
    protected String overTitle() {
        return winLine.isEmpty() ? "平局" : winLine.get(0).color().label() + "棋胜!";
    }

    @Override
    protected String overSub() {
        return "难度: " + currentLevel().label() + " · 共 " + engine().moveCount() + " 手";
    }
}
