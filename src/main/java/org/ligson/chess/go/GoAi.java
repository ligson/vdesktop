package org.ligson.chess.go;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 围棋电脑玩家，三档难度：
 *
 * - {@link AiLevel#BEGINNER} 初级：会吃子 + 气数/邻子评分，前 N 名随机挑（会漏救漏堵）；
 * - {@link AiLevel#INTERMEDIATE} 中级：吃子 > 救打吃 > 避自吃 > 棋形评分（确定性最优）；
 * - {@link AiLevel#ADVANCED} 高级：开局库 + 中级评分粗排候选 + 蒙特卡洛演播（随机自对弈数子胜率）。
 *
 * 只选不落：返回选中的点（null = pass），落子由 UI 宿主做。
 * 所有档都不填自己的真眼（{@link GoEngine#isEye}）。
 */
public class GoAi implements Ai {

    /** 候选点范围：已有棋子周围 RADIUS 格内的空点。 */
    private static final int RADIUS = 2;

    /** 初级在前 N 名里随机挑。 */
    private static final int BEGINNER_POOL = 6;
    /** 高级蒙特卡洛：候选数 x 演播次数。 */
    private static final int MC_CANDIDATES = 18;
    private static final int MC_PLAYOUTS = 40;
    /** 演播总时限（毫秒）：超了就停在已算完的候选上。 */
    private static final long MC_BUDGET_NANOS = 3_000_000_000L;
    /** 单次演播的落子上限。 */
    private static final int PLAYOUT_MOVE_CAP = 250;

    private final AiLevel level;
    private final Profile profile;
    private final Random random = new Random();

    public GoAi(AiLevel level, Profile profile) {
        this.level = level;
        this.profile = profile;
    }

    public AiLevel level() {
        return level;
    }

    @Override
    public Stone nextMove(GameEngine engine, StoneColor color) {
        GoEngine board = (GoEngine) engine;
        List<Stone> cands = candidates(board, color);
        if (cands.isEmpty()) {
            return board.moveCount() == 0 ? new Stone(null, GoEngine.SIZE / 2, GoEngine.SIZE / 2) : null;
        }
        return switch (level) {
            case BEGINNER -> beginnerMove(board, color, cands);
            case INTERMEDIATE -> intermediateMove(board, color, cands);
            case ADVANCED -> advancedMove(board, color, cands);
        };
    }

    // ------------------------------------------------------------------
    // 候选与评分
    // ------------------------------------------------------------------

    /**
     * 候选点：已有棋子周围 RADIUS 格内的空点，剔除己方真眼。
     */
    public static List<Stone> candidates(GoEngine board, StoneColor color) {
        List<Stone> result = new ArrayList<>();
        int n = board.size();
        boolean[][] seen = new boolean[n][n];
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (board.stoneAt(r, c) == null) {
                    continue;
                }
                for (int dr = -RADIUS; dr <= RADIUS; dr++) {
                    for (int dc = -RADIUS; dc <= RADIUS; dc++) {
                        int rr = r + dr;
                        int cc = c + dc;
                        if (board.isEmpty(rr, cc) && !seen[rr][cc] && !board.isEye(color, rr, cc)) {
                            seen[rr][cc] = true;
                            result.add(new Stone(null, rr, cc));
                        }
                    }
                }
            }
        }
        return result;
    }

    /**
     * 棋形评分（中级基准，无噪声）：提子价值 + 落子后气数 + 邻己/邻敌 + 边腹甜区。
     */
    private int score(GoEngine board, Stone c, StoneColor color) {
        GoEngine sim = board.snapshot();
        int captured = sim.play(color, c.row(), c.col());
        if (captured < 0) {
            return Integer.MIN_VALUE;   // 自杀/非法
        }
        int libs = sim.groupLibertiesAt(color, c.row(), c.col());
        int own = 0;
        int opp = 0;
        for (int[] d : NEIGHBORS) {
            StoneColor st = board.stoneAt(c.row() + d[0], c.col() + d[1]);
            if (st == color) {
                own++;
            } else if (st != null) {
                opp++;
            }
        }
        int sweet = 0;
        int edge = Math.min(c.row(), c.col());
        int far = GoEngine.SIZE - 1 - edge;
        int minDist = Math.min(edge, far);
        if (minDist >= 2 && minDist <= GoEngine.SIZE - 4) {
            sweet = 6;
        }
        return captured * 120 + libs * 10 + own * 10 - opp * 7 + sweet
                + profile.zoneBonus(board.size(), c.row(), c.col()) / 10;
    }

    private static final int[][] NEIGHBORS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    // ------------------------------------------------------------------
    // 初级
    // ------------------------------------------------------------------

    private Stone beginnerMove(GoEngine board, StoneColor color, List<Stone> cands) {
        // 能吃就吃（提子最多的，平手随机）
        Stone bestCapture = null;
        int bestCaptured = 0;
        for (Stone c : cands) {
            GoEngine sim = board.snapshot();
            int captured = sim.play(color, c.row(), c.col());
            if (captured > bestCaptured) {
                bestCaptured = captured;
                bestCapture = c;
            }
        }
        if (bestCapture != null) {
            return bestCapture;
        }
        // 评分 + 噪声，前 N 名里随机挑。
        // 噪声按候选预生成：若比较器里现摇 random，同一对候选每次比较结果
        // 都可能不同，TimSort 会报 "Comparison method violates its general contract"
        record Noisy(Stone stone, int key) {}
        List<Noisy> pool = new ArrayList<>(cands.size());
        for (Stone c : cands) {
            pool.add(new Noisy(c, score(board, c, color) + random.nextInt(40)));
        }
        pool.sort(Comparator.comparingInt(Noisy::key).reversed());
        return pool.get(random.nextInt(Math.min(BEGINNER_POOL, pool.size()))).stone();
    }

    // ------------------------------------------------------------------
    // 中级
    // ------------------------------------------------------------------

    private Stone intermediateMove(GoEngine board, StoneColor color, List<Stone> cands) {
        // 1. 吃子最多的（提子相同看落子后气数）
        Stone bestCapture = null;
        int bestCaptured = 0;
        int bestLibs = -1;
        for (Stone c : cands) {
            GoEngine sim = board.snapshot();
            int captured = sim.play(color, c.row(), c.col());
            if (captured < 0) {
                continue;
            }
            int libs = sim.groupLibertiesAt(color, c.row(), c.col());
            if (captured > bestCaptured || (captured == bestCaptured && captured > 0 && libs > bestLibs)) {
                bestCaptured = captured;
                bestLibs = libs;
                bestCapture = c;
            }
        }
        if (bestCapture != null) {
            return bestCapture;
        }
        // 2. 救打吃的块：落子后该块气 >= 2，块越大越值得救
        Stone bestSave = saveAtari(board, color, cands);
        if (bestSave != null) {
            return bestSave;
        }
        // 3. 棋形评分（跳过自吃）
        Stone best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Stone c : cands) {
            int s = score(board, c, color);
            if (s > bestScore) {
                bestScore = s;
                best = c;
            }
        }
        return best == null ? cands.get(0) : best;
    }

    /**
     * 救打吃：己块当前一气，候选落子能让该块气 >= 2；多块可救时救最大的。
     */
    private Stone saveAtari(GoEngine board, StoneColor color, List<Stone> cands) {
        boolean[][] seen = new boolean[board.size()][board.size()];
        Stone best = null;
        int bestSize = 0;
        for (Stone c : cands) {
            for (int[] d : NEIGHBORS) {
                int r = c.row() + d[0];
                int cc = c.col() + d[1];
                if (board.stoneAt(r, cc) != color || seen[r][cc]) {
                    continue;
                }
                List<Stone> group = board.groupAt(color, r, cc);
                for (Stone s : group) {
                    seen[s.row()][s.col()] = true;
                }
                if (board.groupLibertiesAt(color, r, cc) != 1) {
                    continue;
                }
                GoEngine sim = board.snapshot();
                int captured = sim.play(color, c.row(), c.col());
                if (captured < 0) {
                    continue;
                }
                if (sim.groupLibertiesAt(color, c.row(), c.col()) >= 2 && group.size() > bestSize) {
                    bestSize = group.size();
                    best = c;
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // 高级：开局库 + 粗排 + 蒙特卡洛演播
    // ------------------------------------------------------------------

    private Stone advancedMove(GoEngine board, StoneColor color, List<Stone> cands) {
        // 开局库：人类首手的历史应招
        GoEngine.GoMove first = board.historyMoves().get(0);
        if (!first.pass()) {
            Stone book = profile.bookReply(new Stone(first.color(), first.row(), first.col()));
            if (book != null && board.canPlay(book.row(), book.col())) {
                return book;
            }
        }
        // 中级评分粗排（含画像区域加分），取前 MC_CANDIDATES
        List<Stone> ordered = new ArrayList<>(cands);
        ordered.sort(Comparator.comparingInt((Stone c) -> score(board, c, color)).reversed());
        List<Stone> top = ordered.subList(0, Math.min(MC_CANDIDATES, ordered.size()));

        long deadline = System.nanoTime() + MC_BUDGET_NANOS;
        Stone best = top.get(0);
        int bestScore = Integer.MIN_VALUE;
        double bestWinRate = -1;
        for (Stone c : top) {
            if (System.nanoTime() > deadline) {
                break;
            }
            int wins = 0;
            for (int i = 0; i < MC_PLAYOUTS; i++) {
                GoEngine p = board.snapshot();
                p.play(color, c.row(), c.col());
                wins += playout(p, color) ? 1 : 0;
            }
            double winRate = (double) wins / MC_PLAYOUTS;
            int heuristic = score(board, c, color);
            if (winRate > bestWinRate || (winRate == bestWinRate && heuristic > bestScore)) {
                bestWinRate = winRate;
                bestScore = heuristic;
                best = c;
            }
        }
        return best;
    }

    /**
     * 一次随机演播：双方轮流随机落合法非眼点（带提子），到上限或无处可落为止；
     * 终局数子判断 color 是否赢。
     */
    private boolean playout(GoEngine board, StoneColor color) {
        int moves = 0;
        while (moves++ < PLAYOUT_MOVE_CAP && !board.isOver()) {
            StoneColor turn = board.currentTurn();
            if (randomPlayMove(board, turn) == null) {
                board.pass(turn);   // 采样 30 次都没有合法非眼点
            }
        }
        if (!board.isOver()) {
            // 演播截断：直接按当前盘面数子判胜负
            board.scoreNow();
        }
        double[] s = board.scored();
        return color == StoneColor.BLACK ? s[0] > s[1] : s[1] > s[0];
    }

    /** 随机采样若干空点，取第一个合法非眼的；都失败返回 null。 */
    private Stone randomPlayMove(GoEngine board, StoneColor color) {
        int n = board.size();
        for (int attempt = 0; attempt < 30; attempt++) {
            int r = random.nextInt(n);
            int c = random.nextInt(n);
            if (board.stoneAt(r, c) != null || board.isEye(color, r, c)) {
                continue;
            }
            if (board.play(color, r, c) >= 0) {
                return new Stone(color, r, c);   // 已落（play 生效）
            }
        }
        return null;
    }
}