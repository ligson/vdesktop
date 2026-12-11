package org.ligson.chess.gomoku;

import org.junit.jupiter.api.Test;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GomokuEngineTest {

    @Test
    void boardIs15Lines() {
        assertEquals(15, new GomokuEngine().size());
        assertEquals(GomokuEngine.SIZE, new GomokuEngine().size());
    }

    @Test
    void placeAndQuery() {
        GomokuEngine board = new GomokuEngine();
        assertTrue(board.isEmpty(7, 7));
        Stone s = board.place(StoneColor.BLACK, 7, 7);
        assertEquals(StoneColor.BLACK, board.stoneAt(7, 7));
        assertFalse(board.isEmpty(7, 7));
        assertEquals(s, board.moves().get(0));
        assertEquals(StoneColor.WHITE, board.currentTurn());
    }

    @Test
    void placeTwiceThrows() {
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 5, 5);
        assertThrows(IllegalArgumentException.class, () -> board.place(StoneColor.WHITE, 5, 5));
    }

    @Test
    void removeLastRestoresCell() {
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 3, 4);
        board.place(StoneColor.WHITE, 8, 8);
        Stone removed = board.removeLast();
        assertEquals(new Stone(StoneColor.WHITE, 8, 8), removed);
        assertTrue(board.isEmpty(8, 8));
        assertEquals(StoneColor.WHITE, board.currentTurn());
        assertEquals(new Stone(StoneColor.BLACK, 3, 4), board.removeLast());
        assertTrue(board.isEmpty(3, 4));
        assertNull(board.removeLast());
    }

    @Test
    void undoStepIsRemoveLast() {
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 7, 7);
        board.place(StoneColor.WHITE, 7, 8);
        board.undoStep();
        assertEquals(1, board.moveCount());
        assertEquals(StoneColor.WHITE, board.currentTurn());   // 悔掉白棋那手，又该白走
    }

    @Test
    void winHorizontal() {
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 5; i++) {
            board.place(StoneColor.BLACK, 9, 3 + i);
        }
        List<Stone> line = board.winningLine(new Stone(StoneColor.BLACK, 9, 7));
        assertEquals(5, line.size());
        assertTrue(board.isOver());
    }

    @Test
    void winVertical() {
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 5; i++) {
            board.place(StoneColor.WHITE, 2 + i, 10);
        }
        assertEquals(5, board.winningLine(new Stone(StoneColor.WHITE, 6, 10)).size());
    }

    @Test
    void winBothDiagonals() {
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 5; i++) {
            board.place(StoneColor.BLACK, 1 + i, 1 + i);
        }
        assertEquals(5, board.winningLine(new Stone(StoneColor.BLACK, 5, 5)).size());

        GomokuEngine board2 = new GomokuEngine();
        for (int i = 0; i < 5; i++) {
            board2.place(StoneColor.WHITE, 1 + i, 11 - i);
        }
        assertEquals(5, board2.winningLine(new Stone(StoneColor.WHITE, 5, 7)).size());
    }

    @Test
    void winWithExtraStones() {
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 6; i++) {
            board.place(StoneColor.BLACK, 9, 4 + i);
        }
        assertEquals(6, board.winningLine(new Stone(StoneColor.BLACK, 9, 9)).size());
    }

    @Test
    void fourInRowIsNotWin() {
        GomokuEngine board = new GomokuEngine();
        for (int i = 0; i < 4; i++) {
            board.place(StoneColor.BLACK, 9, 4 + i);
        }
        assertTrue(board.winningLine(new Stone(StoneColor.BLACK, 9, 7)).isEmpty());
        assertFalse(board.isOver());
    }

    @Test
    void brokenFiveNotCounted() {
        // X X _ X X X —— 中间空位，最后一手落最右不构成 5 连
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 9, 2);
        board.place(StoneColor.BLACK, 9, 3);
        board.place(StoneColor.WHITE, 9, 4);
        board.place(StoneColor.BLACK, 9, 5);
        board.place(StoneColor.BLACK, 9, 6);
        board.place(StoneColor.BLACK, 9, 7);
        assertTrue(board.winningLine(new Stone(StoneColor.BLACK, 9, 7)).size() < 5);
    }

    @Test
    void tokensRoundTrip() {
        GomokuEngine board = new GomokuEngine();
        board.place(StoneColor.BLACK, 3, 4);
        board.place(StoneColor.WHITE, 8, 8);
        board.place(StoneColor.BLACK, 10, 10);

        GomokuEngine restored = new GomokuEngine();
        restored.restore(board.historyTokens());
        assertEquals(board.historyTokens(), restored.historyTokens());
        assertEquals(StoneColor.BLACK, restored.stoneAt(3, 4));
        assertEquals(StoneColor.WHITE, restored.stoneAt(8, 8));
        assertEquals(StoneColor.BLACK, restored.stoneAt(10, 10));
        assertEquals(StoneColor.WHITE, restored.currentTurn());
        assertEquals(3, restored.moveCount());
    }
}