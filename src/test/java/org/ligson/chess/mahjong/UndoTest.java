package org.ligson.chess.mahjong;

import org.ligson.chess.core.AiLevel;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 悔棋：undoStep 只许剥尾部 token（前缀性质），每级张数守恒，
 * 退到底回到发牌局面；退到中途还能接着打到终局（面板悔棋的语义基础——
 * draws 不入 token，回到"轮到人摸牌"后同种子重演复摸）。
 */
class UndoTest {

    @Test
    void undoWalksBackToDealAndPlaysOn() {
        MahjongEngine live = new MahjongEngine();
        MahjongAi bot = EngineTest.bot(AiLevel.ADVANCED);
        List<String> tokens0 = live.historyTokens();

        int steps = 0;
        while (!live.isOver() && steps++ < 600) {
            EngineTest.stepOnce(live, bot);
        }
        assertTrue(live.isOver(), "600 步没终局");

        // 逐级回退：token 只剥尾 + 张数守恒
        List<String> prev = live.historyTokens();
        while (live.moveCount() > 0) {
            live.undoStep();
            List<String> now = live.historyTokens();
            assertEquals(prev.subList(0, now.size()), now, "undo 只能剥尾部");
            EngineTest.assertConserved(live);
            prev = now;
        }
        assertEquals(tokens0, live.historyTokens());
        assertEquals(MahjongEngine.Phase.WAIT_DRAW, live.phase());
        assertEquals(0, live.turnSeat());
        assertEquals(-1, live.drawnTile());
        for (int s = 0; s < 4; s++) {
            assertEquals(13, live.hand(s).total(), "seat " + s + " 应回到 13 张");
        }

        // 退到中途再打到终局：bot 只看局面，续玩必须走得通
        steps = 0;
        while (live.moveCount() < 20 && !live.isOver() && steps++ < 600) {
            EngineTest.stepOnce(live, bot);
        }
        while (live.moveCount() > 12) {
            live.undoStep();
        }
        EngineTest.assertConserved(live);
        steps = 0;
        while (!live.isOver() && steps++ < 600) {
            EngineTest.stepOnce(live, bot);
            EngineTest.assertConserved(live);
        }
        assertTrue(live.isOver(), "续玩没终局");
    }
}