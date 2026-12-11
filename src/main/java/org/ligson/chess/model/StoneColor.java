package org.ligson.chess.model;

/**
 * 棋子颜色。
 */
public enum StoneColor {

    BLACK,
    WHITE;

    public StoneColor opposite() {
        return this == BLACK ? WHITE : BLACK;
    }

    public String label() {
        return this == BLACK ? "黑" : "白";
    }
}