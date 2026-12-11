package org.ligson.chess.gomoku;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GomokuAiTest {

    /** 临时档案：开局库/区域偏好测试不被用户真档案里的历史条目干扰。 */
    @TempDir
    Path dir;

    private GomokuAi ai(AiLevel level) {
        return new GomokuAi(level, new Profile(dir.resolve("profile.properties")));
    }

    @Test
    void firstMoveOnEmptyBoardIsNearCenter() {
        GomokuEngine board = new GomokuEngine();
        Stone move = ai(AiLevel.INTERMEDIATE).nextMove(board, StoneColor.WHITE);
        int center = GomokuEngine.SIZE / 2;
        assertEquals(center, move.row());
        assertEquals(center, move.col());
    }

    @Test
    void takesWinningMove() {
        // 白棋已有四连（横向 9,4..9,7），黑棋随便摆一个活三
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 4; i++) {
            board.place(StoneColor.WHITE, 9, 4 + i);
        }
        board.place(StoneColor.BLACK, 5, 5);
        board.place(StoneColor.BLACK, 5, 6);
        board.place(StoneColor.BLACK, 5, 7);
        // 白走 9,3 或 9,8 成五连
        Stone move = ai(AiLevel.INTERMEDIATE).nextMove(board, StoneColor.WHITE);
        assertEquals(9, move.row());
        assertTrue(move.col() == 3 || move.col() == 8, "应落子成五连, 实际: " + move);
    }

    @Test
    void blocksOpponentWinningMove() {
        // 黑棋四连（横向 9,4..9,7），白棋三个散子（不成线）—— 白必须堵 9,3 或 9,8
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.WHITE, 2, 2);
        board.place(StoneColor.WHITE, 3, 4);
        board.place(StoneColor.WHITE, 4, 2);
        board.place(StoneColor.BLACK, 9, 4);
        board.place(StoneColor.BLACK, 9, 5);
        board.place(StoneColor.BLACK, 9, 6);
        board.place(StoneColor.BLACK, 9, 7);
        Stone move = ai(AiLevel.INTERMEDIATE).nextMove(board, StoneColor.WHITE);
        assertEquals(9, move.row());
        assertTrue(move.col() == 3 || move.col() == 8, "应堵冲四, 实际: " + move);
    }

    @Test
    void beginnerStillTakesOwnWin() {
        // 初级也会吃自己的一步成五
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 4; i++) {
            board.place(StoneColor.WHITE, 9, 4 + i);
        }
        board.place(StoneColor.BLACK, 5, 5);
        Stone move = ai(AiLevel.BEGINNER).nextMove(board, StoneColor.WHITE);
        assertEquals(9, move.row());
        assertTrue(move.col() == 3 || move.col() == 8, "初级应吃成五连, 实际: " + move);
    }

    @Test
    void advancedBlocksBlockedFour() {
        // 黑四连 9,4..9,7，右端 9,8 被白堵死，左端 9,3 开放 —— 高级必须堵 9,3
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 9, 4);
        board.place(StoneColor.WHITE, 2, 2);
        board.place(StoneColor.BLACK, 9, 5);
        board.place(StoneColor.WHITE, 3, 4);
        board.place(StoneColor.BLACK, 9, 6);
        board.place(StoneColor.WHITE, 9, 8);
        board.place(StoneColor.BLACK, 9, 7);
        board.place(StoneColor.WHITE, 4, 2);
        Stone move = ai(AiLevel.ADVANCED).nextMove(board, StoneColor.WHITE);
        assertEquals(9, move.row());
        assertEquals(3, move.col(), "应堵左端冲四, 实际: " + move);
    }

    @Test
    void advancedUsesOpeningBook() {
        Profile profile = new Profile(dir.resolve("profile.properties"));
        profile.recordOpening(new Stone(StoneColor.BLACK, 7, 7), new Stone(StoneColor.WHITE, 7, 8));
        profile.recordOpening(new Stone(StoneColor.BLACK, 7, 7), new Stone(StoneColor.WHITE, 7, 8));
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 7, 7);
        Stone move = new GomokuAi(AiLevel.ADVANCED, profile).nextMove(board, StoneColor.WHITE);
        assertEquals(7, move.row());
        assertEquals(8, move.col(), "应套用开局库应招, 实际: " + move);
    }

    @Test
    void aiVsAiGameEndsWithWinner() {
        // 冒烟测试：两个中级 AI 互打，应在一百多手内分出胜负
        GomokuEngine board = new GomokuEngine();
        GomokuAi blackAi = ai(AiLevel.INTERMEDIATE);
        GomokuAi whiteAi = ai(AiLevel.INTERMEDIATE);
        StoneColor turn = StoneColor.BLACK;
        Stone last = null;
        int limit = GomokuEngine.SIZE * GomokuEngine.SIZE;
        int count = 0;
        while (count < limit) {
            last = turn == StoneColor.BLACK ? blackAi.nextMove(board, turn) : whiteAi.nextMove(board, turn);
            assertNotNull(last);
            board.place(turn, last.row(), last.col());   // AI 只选不落，颜色由宿主补
            last = new Stone(turn, last.row(), last.col());
            count++;
            if (!board.winningLine(last).isEmpty()) {
                break;
            }
            turn = turn.opposite();
        }
        assertTrue(count < limit, "AI 自对弈应在棋盘下满前结束");
        assertFalse(board.winningLine(last).isEmpty(), "对局应以五连结束, 共 " + count + " 手");
    }

    @Test
    void advancedVsIntermediateSmoke() {
        // 冒烟测试：高级搜索不崩、落子合法，40 手内收场（不强制胜负）
        GomokuEngine board = new GomokuEngine();
        GomokuAi blackAi = ai(AiLevel.ADVANCED);
        GomokuAi whiteAi = ai(AiLevel.INTERMEDIATE);
        StoneColor turn = StoneColor.BLACK;
        int count = 0;
        while (count < 40) {
            Stone last = turn == StoneColor.BLACK ? blackAi.nextMove(board, turn) : whiteAi.nextMove(board, turn);
            assertNotNull(last);
            assertTrue(board.inBounds(last.row(), last.col()));
            board.place(turn, last.row(), last.col());
            count++;
            if (!board.winningLine(last).isEmpty()) {
                break;
            }
            turn = turn.opposite();
        }
        assertEquals(count, board.moveCount());
    }
}