package org.ligson.chess.go;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GoAiTest {

    private static final StoneColor B = StoneColor.BLACK;
    private static final StoneColor W = StoneColor.WHITE;

    @TempDir
    Path dir;

    private GoAi ai(AiLevel level) {
        return new GoAi(level, new Profile(dir.resolve("profile.properties")));
    }

    @Test
    void emptyBoardPlaysTengen() {
        GoEngine g = new GoEngine();
        for (AiLevel level : AiLevel.values()) {
            Stone m = ai(level).nextMove(g, W);
            assertNotNull(m, level + " 空盘首手应下天元");
            assertEquals(9, m.row());
            assertEquals(9, m.col());
        }
    }

    @Test
    void beginnerTakesTheCapture() {
        // 黑单子 (0,0) 被白 (1,0) 挡住后只剩一气 (0,1) —— 初级看见就吃
        GoEngine g = new GoEngine();
        g.play(W, 1, 0);
        g.play(B, 0, 0);
        g.play(W, 10, 10);
        Stone m = ai(AiLevel.BEGINNER).nextMove(g, W);
        assertEquals(0, m.row());
        assertEquals(1, m.col(), "应提掉 (0,0) 的黑子, 实际: " + m);
    }

    @Test
    void intermediateSavesAtariGroup() {
        // 白块 (0,0),(0,1) 一气（气在 (1,1)），黑已围 (0,2),(1,0) —— 中级应先救
        GoEngine g = new GoEngine();
        g.play(W, 0, 0);
        g.play(B, 0, 2);
        g.play(W, 0, 1);
        g.play(B, 1, 0);
        g.play(W, 10, 10);
        assertEquals(1, g.groupLibertiesAt(W, 0, 0), "前提：白块在打吃");
        Stone m = ai(AiLevel.INTERMEDIATE).nextMove(g, W);
        assertEquals(1, m.row());
        assertEquals(1, m.col(), "应接 (1,1) 救块, 实际: " + m);
        // 落子后原块气 >= 2（棋谚：打吃救回）
        GoEngine sim = g.snapshot();
        sim.play(W, m.row(), m.col());
        assertTrue(sim.groupLibertiesAt(W, 0, 0) >= 2);
    }

    @Test
    void beginnerMoveIsLegal() {
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        Stone m = ai(AiLevel.BEGINNER).nextMove(g, W);
        assertNotNull(m);
        assertTrue(g.inBounds(m.row(), m.col()));
        assertTrue(g.isEmpty(m.row(), m.col()));
        assertTrue(Math.abs(m.row() - 9) <= 2 && Math.abs(m.col() - 9) <= 2, "候选应在已有棋子附近");
    }

    @Test
    void advancedUsesOpeningBook() {
        Profile profile = new Profile(dir.resolve("book.properties"));
        profile.recordOpening(new Stone(B, 9, 9), new Stone(W, 9, 10));
        profile.recordOpening(new Stone(B, 9, 9), new Stone(W, 9, 10));
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        Stone m = new GoAi(AiLevel.ADVANCED, profile).nextMove(g, W);
        assertEquals(9, m.row());
        assertEquals(10, m.col(), "应套用开局库应招, 实际: " + m);
    }

    @Test
    void advancedReturnsLegalMove() {
        // 蒙特卡洛演播冒烟：限时 3s 预算内出子且合法
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        g.play(W, 10, 10);
        long t0 = System.nanoTime();
        Stone m = ai(AiLevel.ADVANCED).nextMove(g, B);
        long millis = (System.nanoTime() - t0) / 1_000_000;
        assertNotNull(m);
        assertTrue(g.canPlay(m.row(), m.col()), "应返回合法点, 实际: " + m);
        assertTrue(millis < 15_000, "预算 3s，留足余量, 实际: " + millis + "ms");
    }

    @Test
    void advancedVsIntermediateSmoke() {
        // 冒烟：高级（黑）vs 中级（白）互下 12 手不崩、落子合法
        GoEngine g = new GoEngine();
        GoAi advanced = ai(AiLevel.ADVANCED);
        GoAi intermediate = ai(AiLevel.INTERMEDIATE);
        StoneColor turn = B;
        for (int i = 0; i < 12; i++) {
            Stone m = turn == B ? advanced.nextMove(g, turn) : intermediate.nextMove(g, turn);
            if (m == null) {
                g.pass(turn);
            } else {
                assertTrue(g.canPlay(m.row(), m.col()), "第 " + i + " 手非法: " + m);
                g.play(turn, m.row(), m.col());
            }
            turn = turn.opposite();
        }
        assertTrue(g.moveCount() >= 10);
    }
}