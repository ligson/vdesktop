package org.ligson.chess.go;

import org.junit.jupiter.api.Test;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GoEngineTest {

    private static final StoneColor B = StoneColor.BLACK;
    private static final StoneColor W = StoneColor.WHITE;

    @Test
    void boardIs19Lines() {
        GoEngine g = new GoEngine();
        assertEquals(19, g.size());
        assertEquals(GoEngine.SIZE, g.size());
        assertTrue(g.isEmpty(9, 9));
        assertEquals(B, g.currentTurn());
        assertFalse(g.isOver());
    }

    @Test
    void capturesSingleStone() {
        GoEngine g = new GoEngine();
        g.play(W, 0, 0);
        g.play(B, 0, 1);
        g.play(W, 5, 5);
        int captured = g.play(B, 1, 0);
        assertEquals(1, captured);
        assertNull(g.stoneAt(0, 0), "被提的子应从盘上拿走");
        assertEquals(1, g.prisoners(B), "黑提掉的白子计数");
        assertEquals(0, g.prisoners(W));
        assertEquals(4, g.moveCount());
    }

    @Test
    void capturesMultiStoneGroup() {
        // 白块 (0,0),(0,1),(1,0) 三子，气在 (0,2),(1,1),(2,0) —— 全部围死
        GoEngine g = new GoEngine();
        g.play(W, 0, 0);
        g.play(B, 3, 3);
        g.play(W, 0, 1);
        g.play(B, 3, 4);
        g.play(W, 1, 0);
        g.play(B, 0, 2);
        g.play(B, 5, 5);
        g.play(B, 2, 0);   // 白块气只剩 (1,1)
        g.play(B, 5, 6);
        int captured = g.play(B, 1, 1);   // 提三子
        assertEquals(3, captured);
        assertNull(g.stoneAt(0, 0));
        assertNull(g.stoneAt(0, 1));
        assertNull(g.stoneAt(1, 0));
        assertEquals(3, g.prisoners(B));
    }

    @Test
    void suicideIsForbidden() {
        GoEngine g = new GoEngine();
        g.play(B, 10, 10);
        g.play(W, 0, 1);
        g.play(B, 10, 11);
        g.play(W, 1, 0);
        // 黑 (0,0)：邻子全是白且有气，自身无气 -> 自杀
        assertEquals(-1, g.play(B, 0, 0));
        assertNull(g.stoneAt(0, 0));
        assertEquals(4, g.moveCount(), "非法着不进历史");
    }

    @Test
    void suicideThatCapturesIsLegal() {
        // 同上的形状，但两块白都只剩 (0,0) 一气 -> 黑落下先提白，合法
        GoEngine g = new GoEngine();
        g.play(B, 10, 10);
        g.play(W, 0, 1);
        g.play(B, 10, 11);
        g.play(W, 1, 0);
        g.play(B, 0, 2);   // W(0,1) 气只剩 (0,0)
        g.play(W, 5, 5);
        g.play(B, 1, 1);   // W(1,0) 气只剩 (0,0)
        g.play(W, 5, 6);
        g.play(B, 2, 0);
        g.play(W, 5, 7);
        int captured = g.play(B, 0, 0);
        assertEquals(2, captured);
        assertEquals(B, g.stoneAt(0, 0));
    }

    @Test
    void koPointBlocksImmediateRecapture() {
        GoEngine g = new GoEngine();
        //      col: 0  1  2
        // row0:   .  W  B
        // row1:   W  B  .
        g.play(B, 0, 2);
        g.play(W, 1, 0);
        g.play(B, 1, 1);
        g.play(W, 0, 1);   // 白单子一气，气在 (0,0)
        int captured = g.play(B, 0, 0);   // 黑提 -> 劫
        assertEquals(1, captured);
        assertArrayEquals(new int[]{0, 1}, g.koPoint());

        assertFalse(g.canPlay(0, 1), "劫点不能立即回提");
        assertEquals(-1, g.play(W, 0, 1));

        // 白别处落一手、黑应一手 -> 劫消
        g.play(W, 10, 10);
        g.play(B, 11, 11);
        assertNull(g.koPoint());
        assertTrue(g.canPlay(0, 1));
    }

    @Test
    void twoPassesEndGameAndScore() {
        GoEngine g = new GoEngine();
        // 黑墙第 9 列：两侧空区都只贴黑子 -> 全算黑地
        for (int r = 0; r < 19; r++) {
            g.play(B, r, 9);
        }
        g.pass(B);
        g.pass(W);
        assertTrue(g.isOver());
        assertEquals(2, g.passCount());
        double[] s = g.scored();
        // 黑: 19 子 + 171 + 171 空区
        assertEquals(361.0, s[0], 1e-9);
        assertEquals(7.5, s[1], 1e-9);   // 白 0 + 贴目 7.5
    }

    @Test
    void passResetsOnMove() {
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        g.pass(B);
        assertEquals(1, g.passCount());
        g.play(W, 9, 10);   // 有子落下 -> pass 计数清零
        assertEquals(0, g.passCount());
        assertFalse(g.isOver());
        g.pass(W);
        g.pass(B);
        assertTrue(g.isOver());
    }

    @Test
    void undoRebuildsCapturesAndKo() {
        GoEngine g = new GoEngine();
        g.play(B, 0, 2);
        g.play(W, 1, 0);
        g.play(B, 1, 1);
        g.play(W, 0, 1);
        g.play(B, 0, 0);   // 提子成劫
        assertEquals(1, g.prisoners(B));
        assertArrayEquals(new int[]{0, 1}, g.koPoint());

        g.undo();          // 悔掉提子那手：白子回来、劫点清、提子数清
        assertEquals(W, g.stoneAt(0, 1));
        assertNull(g.stoneAt(0, 0));
        assertEquals(0, g.prisoners(B));
        assertNull(g.koPoint());
        assertEquals(4, g.moveCount());

        while (g.moveCount() > 0) {
            g.undo();
        }
        assertEquals(0, g.moveCount());
        assertTrue(g.isEmpty(9, 9));
    }

    @Test
    void historyTokensAndRestore() {
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        g.play(W, 9, 10);
        g.pass(B);
        List<String> tokens = g.historyTokens();
        assertEquals(List.of("9.9", "9.10", "P"), tokens);

        GoEngine h = new GoEngine();
        h.restore(tokens);
        assertEquals(3, h.moveCount());
        assertEquals(W, h.currentTurn());
        assertEquals(1, h.passCount());
        assertFalse(h.isOver());

        // 双 pass 重演 -> 终局
        h.restore(List.of("9.9", "9.10", "P", "P"));
        assertTrue(h.isOver());
        assertEquals(B, h.currentTurn());   // 最后一手是白 pass
    }

    @Test
    void restoreReplaysCaptures() {
        // 注意 restore 按黑先重演，摆局也要黑先
        GoEngine g = new GoEngine();
        g.play(B, 0, 0);
        g.play(W, 0, 1);
        g.play(B, 5, 5);
        g.play(W, 1, 0);   // 提掉 (0,0) 黑子
        assertEquals(1, g.prisoners(W));
        List<String> tokens = g.historyTokens();

        GoEngine h = new GoEngine();
        h.restore(tokens);
        assertNull(h.stoneAt(0, 0), "重演应复算提子");
        assertEquals(W, h.stoneAt(0, 1));
        assertEquals(1, h.prisoners(W));
    }

    @Test
    void snapshotIsIndependent() {
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        GoEngine snap = g.snapshot();
        snap.play(W, 9, 10);
        assertEquals(W, snap.stoneAt(9, 10));
        assertNull(g.stoneAt(9, 10), "演播副本不碰主盘");
        assertEquals(1, g.moveCount());
    }

    @Test
    void groupQueries() {
        GoEngine g = new GoEngine();
        g.play(B, 9, 9);
        g.play(B, 9, 10);
        g.play(W, 3, 3);
        assertEquals(2, g.groupAt(B, 9, 9).size());
        assertEquals(6, g.groupLibertiesAt(B, 9, 9));
        assertFalse(g.isEye(B, 9, 9));
    }
}