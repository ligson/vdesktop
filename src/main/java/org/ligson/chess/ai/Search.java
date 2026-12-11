package org.ligson.chess.ai;

import org.ligson.chess.model.Axis;
import org.ligson.chess.model.Board;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 高级 AI 的搜索引擎：在启发式排序出的前 K 个候选点上做 negamax + alpha-beta。
 *
 * - 深度 4（AI-人-AI-人），叶子节点用"5 格滑窗"整盘评估；
 * - 任何节点出现五连立即返回胜负分（越晚赢分越低，鼓励快赢）；
 * - 节点数上限保护，超时就停在当前最优解。
 */
public final class Search {

    public static final int MAX_DEPTH = 4;
    public static final int K = 10;

    private static final int WIN = 10_000_000;
    private static final long NODE_CAP = 80_000;

    /** 5 格滑窗分值：窗内己方 n 子、对方 0 子的分。 */
    private static final int[] WINDOW_SCORE = {0, 2, 12, 120, 1500, 100000};

    private long nodes;

    private record Scored(Stone stone, int weight) {
    }

    /**
     * 在已排序的候选点上搜出最佳落点（调用方负责落子/悔子？不——本方法直接落子并返回落下的棋子）。
     */
    public Stone bestMove(Board board, StoneColor color, List<Stone> ordered) {
        nodes = 0;
        Stone best = ordered.get(0);
        int bestValue = Integer.MIN_VALUE;
        int alpha = Integer.MIN_VALUE;
        int beta = Integer.MAX_VALUE;

        for (Stone c : ordered) {
            board.place(color, c.row(), c.col());
            Stone placed = new Stone(color, c.row(), c.col());
            int value;
            if (board.winningLine(placed).size() >= 5) {
                value = WIN;
            } else {
                value = -negamax(board, color.opposite(), MAX_DEPTH - 1, -beta, -alpha);
            }
            board.removeLast();
            if (value > bestValue) {
                bestValue = value;
                best = c;
            }
            if (value > alpha) {
                alpha = value;
            }
        }
        return board.place(color, best.row(), best.col());
    }

    private int negamax(Board board, StoneColor color, int depth, int alpha, int beta) {
        if (depth == 0 || nodes > NODE_CAP) {
            return evaluate(board, color);
        }
        nodes++;
        int value = Integer.MIN_VALUE;
        for (Stone c : orderedCandidates(board, color)) {
            board.place(color, c.row(), c.col());
            Stone placed = new Stone(color, c.row(), c.col());
            int v;
            if (board.winningLine(placed).size() >= 5) {
                v = WIN - (MAX_DEPTH - depth);
            } else {
                v = -negamax(board, color.opposite(), depth - 1, -beta, -alpha);
            }
            board.removeLast();
            if (v > value) {
                value = v;
            }
            if (value > alpha) {
                alpha = value;
            }
            if (alpha >= beta) {
                break;
            }
        }
        return value == Integer.MIN_VALUE ? evaluate(board, color) : value;
    }

    /**
     * 搜索内部用的候选点：半径 2 内空点，按"己方+对方棋形分"粗排取前 K。
     */
    private List<Stone> orderedCandidates(Board board, StoneColor color) {
        List<Stone> cands = AiPlayer.candidates(board);
        List<Scored> scored = new ArrayList<>(cands.size());
        for (Stone c : cands) {
            int s = AiPlayer.shapeScore(board, c, color) + AiPlayer.shapeScore(board, c, color.opposite());
            scored.add(new Scored(c, s));
        }
        scored.sort(Comparator.comparingInt(Scored::weight).reversed());
        List<Stone> top = new ArrayList<>();
        for (Scored s : scored.subList(0, Math.min(K, scored.size()))) {
            top.add(s.stone());
        }
        return top;
    }

    /**
     * 整盘评估（相对 color 视角）：沿四个轴向滑 5 格窗，
     * 窗内无对方子按己方子数加分，无己方子按对方子数减分（防守略打折）。
     */
    static int evaluate(Board board, StoneColor color) {
        int score = 0;
        for (Axis axis : Axis.values()) {
            for (int r = 0; r < Board.SIZE; r++) {
                for (int c = 0; c < Board.SIZE; c++) {
                    // 只从线起点开始滑窗
                    if (board.inBounds(r - axis.dRow(), c - axis.dCol())) {
                        continue;
                    }
                    int rr = r;
                    int cc = c;
                    // 先数这条线有多长
                    int len = 0;
                    while (board.inBounds(rr, cc)) {
                        len++;
                        rr += axis.dRow();
                        cc += axis.dCol();
                    }
                    for (int i = 0; i + 5 <= len; i++) {
                        int mine = 0;
                        int opp = 0;
                        int ar = r;
                        int ac = c;
                        for (int j = 0; j < 5; j++) {
                            StoneColor st = board.stoneAt(ar, ac);
                            if (st == color) {
                                mine++;
                            } else if (st != null) {
                                opp++;
                            }
                            ar += axis.dRow();
                            ac += axis.dCol();
                        }
                        if (opp == 0 && mine > 0) {
                            score += WINDOW_SCORE[mine];
                        } else if (mine == 0 && opp > 0) {
                            score -= (WINDOW_SCORE[opp] * 9) / 10;
                        }
                    }
                }
            }
        }
        return score;
    }
}