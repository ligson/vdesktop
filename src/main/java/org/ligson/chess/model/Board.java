package org.ligson.chess.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 棋盘：19x19 的落子状态 + 落子历史（支持悔棋）+ 胜负判定。
 */
public final class Board {

    public static final int SIZE = 19;

    private final StoneColor[][] grid = new StoneColor[SIZE][SIZE];
    private final List<Stone> moves = new ArrayList<>();

    public boolean inBounds(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }

    public StoneColor stoneAt(int row, int col) {
        if (!inBounds(row, col)) {
            return null;
        }
        return grid[row][col];
    }

    public boolean isEmpty(int row, int col) {
        return inBounds(row, col) && grid[row][col] == null;
    }

    /**
     * 落一枚棋子，返回落下的棋子。
     */
    public Stone place(StoneColor color, int row, int col) {
        if (!isEmpty(row, col)) {
            throw new IllegalArgumentException("位置已被占用: (" + row + "," + col + ")");
        }
        grid[row][col] = color;
        Stone stone = new Stone(color, row, col);
        moves.add(stone);
        return stone;
    }

    /**
     * 悔掉最后一手，返回被悔掉的棋子（无棋可悔返回 null）。
     */
    public Stone removeLast() {
        if (moves.isEmpty()) {
            return null;
        }
        Stone last = moves.remove(moves.size() - 1);
        grid[last.row()][last.col()] = null;
        return last;
    }

    public List<Stone> moves() {
        return Collections.unmodifiableList(moves);
    }

    public int moveCount() {
        return moves.size();
    }

    public boolean isFull() {
        return moves.size() == SIZE * SIZE;
    }

    /**
     * 当前该谁走：黑先，之后轮流。
     */
    public StoneColor currentTurn() {
        if (moves.isEmpty()) {
            return StoneColor.BLACK;
        }
        return moves.get(moves.size() - 1).color().opposite();
    }

    /**
     * 以 last 为最新一手做胜负判定：沿四个轴向数连子，>= 5 连即获胜。
     *
     * @return 获胜的那串棋子（含 last），未获胜返回空列表。
     */
    public List<Stone> winningLine(Stone last) {
        for (Axis axis : Axis.values()) {
            List<Stone> line = new ArrayList<>();
            line.add(last);
            collectLine(line, last, axis);
            collectLineBack(line, last, axis);
            if (line.size() >= 5) {
                return line;
            }
        }
        return Collections.emptyList();
    }

    private void collectLine(List<Stone> line, Stone from, Axis axis) {
        int r = from.row() + axis.dRow();
        int c = from.col() + axis.dCol();
        while (inBounds(r, c) && grid[r][c] == from.color()) {
            line.add(new Stone(from.color(), r, c));
            r += axis.dRow();
            c += axis.dCol();
        }
    }

    private void collectLineBack(List<Stone> line, Stone from, Axis axis) {
        int r = from.row() - axis.dRow();
        int c = from.col() - axis.dCol();
        while (inBounds(r, c) && grid[r][c] == from.color()) {
            line.add(new Stone(from.color(), r, c));
            r -= axis.dRow();
            c -= axis.dCol();
        }
    }
}