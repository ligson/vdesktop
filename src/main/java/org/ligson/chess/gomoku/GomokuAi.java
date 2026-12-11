package org.ligson.chess.gomoku;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Axis;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 五子棋电脑玩家，三档难度：
 *
 * - {@link AiLevel#BEGINNER} 初级：进攻贪心（基本不看对方）+ 前 N 名随机挑，会漏堵；
 * - {@link AiLevel#INTERMEDIATE} 中级：成五 > 堵五 > 棋形评分（攻 + 0.8 守），确定性取最优；
 * - {@link AiLevel#ADVANCED} 高级：开局库 + 画像修正的候选排序 + negamax 搜索（见 {@link Search}）。
 *
 * 棋形分按"该点落子后，所在轴向形成的连子数 + 两端是否被堵"查表：
 * 连五 > 活四 > 冲四 > 活三 > 眠三 > 活二 ...
 *
 * 只选不落：返回选中的点，落子由 UI 宿主做（历史/画像/悔棋统一记账）。
 */
public class GomokuAi implements Ai {

    /** 候选点范围：已有棋子周围 RADIUS 格内的空点。 */
    private static final int RADIUS = 2;

    /** 中级固定防守权重 x/10。 */
    private static final int DEFENSE_WEIGHT = 8;

    private static final int SCORE_FIVE = 10_000_000;
    private static final int SCORE_LIVE_FOUR = 1_000_000;
    private static final int SCORE_RUSH_FOUR = 100_000;
    private static final int SCORE_LIVE_THREE = 50_000;
    private static final int SCORE_SLEEP_THREE = 5_000;
    private static final int SCORE_LIVE_TWO = 2_000;
    private static final int SCORE_SLEEP_TWO = 200;
    private static final int SCORE_LIVE_ONE = 100;
    private static final int SCORE_SLEEP_ONE = 20;

    /** 初级在前 N 名里随机挑。 */
    private static final int BEGINNER_POOL = 4;

    private final AiLevel level;
    private final Profile profile;
    private final Random random = new Random();
    private final Search search = new Search();

    public GomokuAi(AiLevel level, Profile profile) {
        this.level = level;
        this.profile = profile;
    }

    public AiLevel level() {
        return level;
    }

    @Override
    public Stone nextMove(GameEngine engine, StoneColor color) {
        GomokuEngine board = (GomokuEngine) engine;
        return switch (level) {
            case BEGINNER -> beginnerMove(board, color);
            case INTERMEDIATE -> intermediateMove(board, color);
            case ADVANCED -> advancedMove(board, color);
        };
    }

    // ------------------------------------------------------------------
    // 初级
    // ------------------------------------------------------------------

    private Stone beginnerMove(GomokuEngine board, StoneColor color) {
        List<Stone> cands = candidates(board);
        if (cands.isEmpty()) {
            return center(board);
        }
        // 自己能一步成五连还是要吃的
        for (Stone c : cands) {
            if (makesLine(board, c, color, 5)) {
                return c;
            }
        }
        // 进攻贪心 + 噪声，前 N 名里随机挑一个（漏堵是初级的主要弱点）。
        // 噪声按候选预生成：若比较器里现摇 random，同一对候选每次比较结果
        // 都可能不同，TimSort 会报 "Comparison method violates its general contract"
        record Noisy(Stone stone, int key) {}
        List<Noisy> pool = new ArrayList<>(cands.size());
        for (Stone c : cands) {
            pool.add(new Noisy(c, shapeScore(board, c, color) + random.nextInt(600)));
        }
        pool.sort(Comparator.comparingInt(Noisy::key).reversed());
        return pool.get(random.nextInt(Math.min(BEGINNER_POOL, pool.size()))).stone();
    }

    // ------------------------------------------------------------------
    // 中级
    // ------------------------------------------------------------------

    private Stone intermediateMove(GomokuEngine board, StoneColor color) {
        List<Stone> cands = candidates(board);
        if (cands.isEmpty()) {
            return center(board);
        }
        // 1. 自己能一步成五连 -> 直接赢
        for (Stone c : cands) {
            if (makesLine(board, c, color, 5)) {
                return c;
            }
        }
        // 2. 对方能一步成五连 -> 堵（多个堵点时取评分最高的）
        Stone bestBlock = null;
        int bestBlockScore = Integer.MIN_VALUE;
        for (Stone c : cands) {
            if (makesLine(board, c, color.opposite(), 5)) {
                int score = score(board, c, color, DEFENSE_WEIGHT / 10.0);
                if (score > bestBlockScore) {
                    bestBlockScore = score;
                    bestBlock = c;
                }
            }
        }
        if (bestBlock != null) {
            return bestBlock;
        }
        // 3. 启发式评分
        Stone best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Stone c : cands) {
            int score = score(board, c, color, DEFENSE_WEIGHT / 10.0);
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private int score(GomokuEngine board, Stone candidate, StoneColor color, double defenseWeight) {
        return shapeScore(board, candidate, color)
                + (int) (shapeScore(board, candidate, color.opposite()) * defenseWeight);
    }

    // ------------------------------------------------------------------
    // 高级：开局库 + 画像修正排序 + negamax
    // ------------------------------------------------------------------

    private Stone advancedMove(GomokuEngine board, StoneColor color) {
        // 开局库：人类首手的历史应招
        if (board.moveCount() == 1) {
            Stone book = profile.bookReply(board.moves().get(0));
            if (book != null && board.isEmpty(book.row(), book.col())) {
                return book;
            }
        }
        List<Stone> cands = candidates(board);
        if (cands.isEmpty()) {
            return center(board);
        }
        // 画像修正的候选排序：攻 + 画像加权的守 + 区域亲和加分
        double defW = profile.defenseWeight();
        List<Stone> ordered = new ArrayList<>(cands);
        ordered.sort(Comparator.comparingInt((Stone c) -> advancedScore(board, c, color, defW)).reversed());
        int k = Math.min(Search.K, ordered.size());
        return search.bestMove(board, color, ordered.subList(0, k));
    }

    private int advancedScore(GomokuEngine board, Stone candidate, StoneColor color, double defW) {
        int attack = shapeScore(board, candidate, color);
        int defense = axisWeightedShapeScore(board, candidate, color.opposite());
        return attack + (int) (defense * defW) + profile.zoneBonus(board.size(), candidate.row(), candidate.col());
    }

    /**
     * 棋形分，但按"人类轴向偏好"给各轴威胁加权：人类越常连的轴，其威胁评估越重。
     */
    private int axisWeightedShapeScore(GomokuEngine board, Stone candidate, StoneColor color) {
        int total = 0;
        for (Axis axis : Axis.values()) {
            int count = 1;
            int openEnds = 0;
            int r = candidate.row() + axis.dRow();
            int c = candidate.col() + axis.dCol();
            while (board.inBounds(r, c) && board.stoneAt(r, c) == color) {
                count++;
                r += axis.dRow();
                c += axis.dCol();
            }
            if (board.inBounds(r, c) && board.stoneAt(r, c) == null) {
                openEnds++;
            }
            r = candidate.row() - axis.dRow();
            c = candidate.col() - axis.dCol();
            while (board.inBounds(r, c) && board.stoneAt(r, c) == color) {
                count++;
                r -= axis.dRow();
                c -= axis.dCol();
            }
            if (board.inBounds(r, c) && board.stoneAt(r, c) == null) {
                openEnds++;
            }
            double boost = Math.max(0.7, Math.min(1.3, 1 + 0.3 * profile.axisAffinity(axis.ordinal())));
            total += (int) Math.round(patternScore(count, openEnds) * boost);
        }
        return total;
    }

    // ------------------------------------------------------------------
    // 公共棋形计算
    // ------------------------------------------------------------------

    private static Stone center(GomokuEngine board) {
        return new Stone(null, board.size() / 2, board.size() / 2);
    }

    /**
     * 候选点：已有棋子周围 RADIUS 格内的空点。
     */
    public static List<Stone> candidates(GomokuEngine board) {
        List<Stone> result = new ArrayList<>();
        int n = board.size();
        boolean[][] seen = new boolean[n][n];
        for (Stone s : board.moves()) {
            for (int r = Math.max(0, s.row() - RADIUS); r <= Math.min(n - 1, s.row() + RADIUS); r++) {
                for (int c = Math.max(0, s.col() - RADIUS); c <= Math.min(n - 1, s.col() + RADIUS); c++) {
                    if (board.isEmpty(r, c) && !seen[r][c]) {
                        seen[r][c] = true;
                        result.add(new Stone(null, r, c));
                    }
                }
            }
        }
        return result;
    }

    /**
     * 假设 color 落在 candidate，沿四个轴向统计棋形并查表求和（不加权版本）。
     */
    public static int shapeScore(GomokuEngine board, Stone candidate, StoneColor color) {
        int total = 0;
        for (Axis axis : Axis.values()) {
            int count = 1;
            int openEnds = 0;

            int r = candidate.row() + axis.dRow();
            int c = candidate.col() + axis.dCol();
            while (board.inBounds(r, c) && board.stoneAt(r, c) == color) {
                count++;
                r += axis.dRow();
                c += axis.dCol();
            }
            if (board.inBounds(r, c) && board.stoneAt(r, c) == null) {
                openEnds++;
            }

            r = candidate.row() - axis.dRow();
            c = candidate.col() - axis.dCol();
            while (board.inBounds(r, c) && board.stoneAt(r, c) == color) {
                count++;
                r -= axis.dRow();
                c -= axis.dCol();
            }
            if (board.inBounds(r, c) && board.stoneAt(r, c) == null) {
                openEnds++;
            }

            total += patternScore(count, openEnds);
        }
        return total;
    }

    private static int patternScore(int count, int openEnds) {
        if (count >= 5) {
            return SCORE_FIVE;
        }
        return switch (count) {
            case 4 -> openEnds == 2 ? SCORE_LIVE_FOUR : (openEnds == 1 ? SCORE_RUSH_FOUR : 0);
            case 3 -> openEnds == 2 ? SCORE_LIVE_THREE : (openEnds == 1 ? SCORE_SLEEP_THREE : 0);
            case 2 -> openEnds == 2 ? SCORE_LIVE_TWO : (openEnds == 1 ? SCORE_SLEEP_TWO : 0);
            case 1 -> openEnds == 2 ? SCORE_LIVE_ONE : (openEnds == 1 ? SCORE_SLEEP_ONE : 0);
            default -> 0;
        };
    }

    /**
     * 试算：color 落在 candidate 后能否形成 length 连。
     */
    private boolean makesLine(GomokuEngine board, Stone candidate, StoneColor color, int length) {
        board.place(color, candidate.row(), candidate.col());
        try {
            Stone placed = new Stone(color, candidate.row(), candidate.col());
            return board.winningLine(placed).size() >= length;
        } finally {
            board.removeLast();
        }
    }
}