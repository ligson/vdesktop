package org.ligson.chess.model;

/**
 * 一颗棋子：颜色 + 棋盘坐标（行列从 0 开始）。
 */
public record Stone(StoneColor color, int row, int col) {
}