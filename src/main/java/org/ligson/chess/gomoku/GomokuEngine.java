package org.ligson.chess.gomoku;

import org.ligson.chess.core.GameEngine;
import org.ligson.chess.model.Axis;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 五子棋棋盘：15x15 落子状态 + 落子历史（支持悔棋）+ 连五判定。
 *
 * 标准五子棋是 15 路棋盘（19 路是围棋的），星位与天元按 15 路摆。
 */
public final class GomokuEngine implements GameEngine {

    public static final int SIZE = 15;

    private final StoneColor[][] grid = new StoneColor[SIZE][SIZE];
    private final List<Stone> moves = new ArrayList<>();

    @Override
    public int size() {
        return SIZE;
    }

    @Override
    public boolean inBounds(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }

    @Override
    public StoneColor stoneAt(int row, int col) {
        if (!inBounds(row, col)) {
            return null;
        }
        return grid[row][col];
    }

    @Override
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

    @Override
    public void undoStep() {
        removeLast();
    }

    @Override
    public int moveCount() {
        return moves.size();
    }

    public boolean isFull() {
        return moves.size() == SIZE * SIZE;
    }

    /**
     * 当前该谁走：黑先，之后轮流。
     */
    @Override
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

    @Override
    public boolean isOver() {
        if (moves.isEmpty()) {
            return false;
        }
        return !winningLine(moves.get(moves.size() - 1)).isEmpty() || isFull();
    }

    @Override
    public List<String> historyTokens() {
        List<String> tokens = new ArrayList<>(moves.size());
        for (Stone s : moves) {
            tokens.add(s.row() + "." + s.col());
        }
        return tokens;
    }

    @Override
    public void restore(List<String> tokens) {
        while (removeLast() != null) {
            // 清空棋盘
        }
        for (String token : tokens) {
            String[] parts = token.split("\\.");
            place(currentTurn(), Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        }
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