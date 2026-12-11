package org.ligson.chess.model;

/**
 * 棋盘的四个轴向（每个轴向包含正反两个方向）。
 */
public enum Axis {

    HORIZONTAL(0, 1),
    VERTICAL(1, 0),
    DIAGONAL(1, 1),
    ANTIDIAGONAL(1, -1);

    private final int dRow;
    private final int dCol;

    Axis(int dRow, int dCol) {
        this.dRow = dRow;
        this.dCol = dCol;
    }

    public int dRow() {
        return dRow;
    }

    public int dCol() {
        return dCol;
    }
}