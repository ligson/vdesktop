package org.ligson.chess.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BoardTest {

    @Test
    void placeAndQuery() {
        Board board = new Board();
        assertTrue(board.isEmpty(9, 9));
        Stone s = board.place(StoneColor.BLACK, 9, 9);
        assertEquals(StoneColor.BLACK, board.stoneAt(9, 9));
        assertFalse(board.isEmpty(9, 9));
        assertEquals(s, board.moves().get(0));
        assertEquals(StoneColor.WHITE, board.currentTurn());
    }

    @Test
    void placeTwiceThrows() {
        Board board = new Board();
        board.place(StoneColor.BLACK, 5, 5);
        assertThrows(IllegalArgumentException.class, () -> board.place(StoneColor.WHITE, 5, 5));
    }

    @Test
    void removeLastRestoresCell() {
        Board board = new Board();
        board.place(StoneColor.BLACK, 3, 4);
        board.place(StoneColor.WHITE, 8, 8);
        Stone removed = board.removeLast();
        assertEquals(new Stone(StoneColor.WHITE, 8, 8), removed);
        assertTrue(board.isEmpty(8, 8));
        assertEquals(StoneColor.WHITE, board.currentTurn());
        // 还剩黑棋那一手
        assertEquals(new Stone(StoneColor.BLACK, 3, 4), board.removeLast());
        assertTrue(board.isEmpty(3, 4));
        // 空棋盘再悔 -> null
        assertNull(board.removeLast());
    }

    @Test
    void winHorizontal() {
        Board board = new Board();
        for (int i = 0; i < 5; i++) {
            board.place(StoneColor.BLACK, 9, 3 + i);
        }
        List<Stone> line = board.winningLine(new Stone(StoneColor.BLACK, 9, 7));
        assertEquals(5, line.size());
    }

    @Test
    void winVertical() {
        Board board = new Board();
        for (int i = 0; i < 5; i++) {
            board.place(StoneColor.WHITE, 2 + i, 10);
        }
        assertEquals(5, board.winningLine(new Stone(StoneColor.WHITE, 6, 10)).size());
    }

    @Test
    void winBothDiagonals() {
        Board board = new Board();
        for (int i = 0; i < 5; i++) {
            board.place(StoneColor.BLACK, 1 + i, 1 + i);
        }
        assertEquals(5, board.winningLine(new Stone(StoneColor.BLACK, 5, 5)).size());

        Board board2 = new Board();
        for (int i = 0; i < 5; i++) {
            board2.place(StoneColor.WHITE, 1 + i, 17 - i);
        }
        assertEquals(5, board2.winningLine(new Stone(StoneColor.WHITE, 5, 13)).size());
    }

    @Test
    void winWithExtraStones() {
        // 6 连也算赢（>=5）
        Board board = new Board();
        for (int i = 0; i < 6; i++) {
            board.place(StoneColor.BLACK, 9, 4 + i);
        }
        assertEquals(6, board.winningLine(new Stone(StoneColor.BLACK, 9, 9)).size());
    }

    @Test
    void fourInRowIsNotWin() {
        Board board = new Board();
        for (int i = 0; i < 4; i++) {
            board.place(StoneColor.BLACK, 9, 4 + i);
        }
        assertTrue(board.winningLine(new Stone(StoneColor.BLACK, 9, 7)).isEmpty());
    }

    @Test
    void brokenFiveNotCounted() {
        // X X _ X X X —— 中间空位，最后一手落最右不构成 5 连
        Board board = new Board();
        board.place(StoneColor.BLACK, 9, 2);
        board.place(StoneColor.BLACK, 9, 3);
        board.place(StoneColor.WHITE, 9, 4);
        board.place(StoneColor.BLACK, 9, 5);
        board.place(StoneColor.BLACK, 9, 6);
        board.place(StoneColor.BLACK, 9, 7);
        assertTrue(board.winningLine(new Stone(StoneColor.BLACK, 9, 7)).size() < 5);
    }
}