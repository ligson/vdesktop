package org.ligson.chess.xiangqi;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;
import org.ligson.chess.xiangqi.XiangqiEngine.Kind;
import org.ligson.chess.xiangqi.XiangqiEngine.Move;
import org.ligson.chess.xiangqi.XiangqiEngine.Piece;
import org.ligson.chess.xiangqi.XiangqiEngine.XMove;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 象棋三档 AI。
 *
 * - 初级：贪吃 + 噪声池，会送吃；
 * - 中级：子力 + 位置分，能看出送吃（落点被小子白吃就绕开）；
 * - 高级：MVV-LVA 排序的 3 层 α-β 搜索 + 开局库 + 区域偏好随你进化。
 *
 * 走法用 Stone 编码返回（fr*10+tr, fc*10+tc），面板/AI 两侧 {@link XiangqiEngine#decode}。
 */
public class XiangqiAi implements Ai {

    private final AiLevel level;
    private final Profile profile;
    private final Random random = new Random();

    /** 子力分（车马炮仕相兵的经典次序，帅不吃）。 */
    private static final int[] VALUE = {900, 400, 120, 120, 10000, 450, 100};

    private static int value(Kind kind) {
        return VALUE[kind.ordinal()];
    }

    /** 高级搜索深度与限时。 */
    private static final int DEPTH = 3;
    private static final long TIME_BUDGET_MS = 3000;
    /** α-β 边界（评估分不会超过这个量级；别用 Integer.MIN_VALUE，取负会溢出）。 */
    private static final int INF = 1_000_000;

    public XiangqiAi(AiLevel level, Profile profile) {
        this.level = level;
        this.profile = profile;
    }

    @Override
    public Stone nextMove(GameEngine engine, StoneColor color) {
        XiangqiEngine x = (XiangqiEngine) engine;
        List<Move> cands = x.legalMoves(color);
        if (cands.isEmpty()) {
            return null;
        }
        Move chosen = switch (level) {
            case BEGINNER -> beginnerMove(x, color, cands);
            case INTERMEDIATE -> intermediateMove(x, color, cands);
            case ADVANCED -> advancedMove(x, color, cands);
        };
        return XiangqiEngine.encode(chosen.xmove());
    }

    // ------------------------------------------------------------------
    // 初级：贪吃 + 噪声
    // ------------------------------------------------------------------

    private record Noisy(Move move, int key) {
    }

    private Move beginnerMove(XiangqiEngine x, StoneColor color, List<Move> cands) {
        // 有白吃的子先吃
        Move bestCapture = null;
        for (Move m : cands) {
            if (m.captured() != null
                    && (bestCapture == null || value(m.captured().kind()) > value(bestCapture.captured().kind()))) {
                bestCapture = m;
            }
        }
        if (bestCapture != null) {
            return bestCapture;
        }
        // 否则在"位置分 + 噪声"的前几名里随机挑一个（会送吃，像个新手）
        List<Noisy> pool = new ArrayList<>(cands.size());
        for (Move m : cands) {
            pool.add(new Noisy(m, pst(m.piece(), m.tr(), m.tc()) + random.nextInt(150)));
        }
        pool.sort(Comparator.comparingInt(Noisy::key).reversed());
        return pool.get(random.nextInt(Math.min(6, pool.size()))).move();
    }

    // ------------------------------------------------------------------
    // 中级：子力 + 位置 + 送吃保护
    // ------------------------------------------------------------------

    private Move intermediateMove(XiangqiEngine x, StoneColor color, List<Move> cands) {
        Move best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Move m : cands) {
            int score = m.captured() != null ? value(m.captured().kind()) * 10 : 0;
            score += pst(m.piece(), m.tr(), m.tc());
            x.move(m);
            try {
                // 送吃检测：落点被对方攻击，且对方出的子比自己的便宜 -> 亏多少减多少
                int cheapest = cheapestAttacker(x, m.piece().color().opposite(), m.tr(), m.tc());
                if (cheapest >= 0 && cheapest < value(m.piece().kind())) {
                    score -= value(m.piece().kind()) - cheapest;
                }
                if (x.inCheck(m.piece().color().opposite())) {
                    score += 15;
                }
            } finally {
                x.undoStep();
            }
            if (score > bestScore) {
                bestScore = score;
                best = m;
            }
        }
        return best;
    }

    /** 攻击 (r,c) 的最便宜敌子子力分；没人攻击返回 -1。 */
    private int cheapestAttacker(XiangqiEngine x, StoneColor enemy, int r, int c) {
        int cheapest = -1;
        for (int rr = 0; rr < XiangqiEngine.ROWS; rr++) {
            for (int cc = 0; cc < XiangqiEngine.COLS; cc++) {
                Piece p = x.pieceAt(rr, cc);
                if (p != null && p.color() == enemy
                        && x.attacksTarget(p, rr, cc, r, c)) {
                    int v = value(p.kind());
                    if (cheapest < 0 || v < cheapest) {
                        cheapest = v;
                    }
                }
            }
        }
        return cheapest;
    }

    // ------------------------------------------------------------------
    // 高级：开局库 + 3 层 α-β
    // ------------------------------------------------------------------

    private Move advancedMove(XiangqiEngine x, StoneColor color, List<Move> cands) {
        // 开局库：人类首手应过招（出现 >= 2 次才可信）
        if (x.moveCount() == 1) {
            Move first = x.firstMove();
            Stone reply = profile.bookReply(new Stone(null, first.fr(), first.fc()));
            if (reply != null) {
                int encR = reply.row();
                int encC = reply.col();
                for (Move m : cands) {
                    if (m.fr() * 10 + m.tr() == encR && m.fc() * 10 + m.tc() == encC) {
                        return m;
                    }
                }
            }
        }

        // 根节点排序：吃子优先（MVV-LVA），区域偏好参与排序但不主导
        cands.sort(rootScore(x, color));

        long deadline = System.currentTimeMillis() + TIME_BUDGET_MS;
        Move best = cands.get(0);
        int bestScore = -INF;
        int alpha = -INF;
        for (Move m : cands) {
            x.move(m);
            int score;
            try {
                score = -negamax(x, m.piece().color().opposite(), DEPTH - 1, -INF, -alpha);
            } finally {
                x.undoStep();
            }
            if (System.currentTimeMillis() > deadline) {
                break;
            }
            if (score > bestScore) {
                bestScore = score;
                best = m;
                alpha = Math.max(alpha, score);
            }
        }
        return best;
    }

    private Comparator<Move> rootScore(XiangqiEngine x, StoneColor color) {
        return Comparator.comparingInt(m -> {
            int s = 0;
            if (m.captured() != null) {
                s += value(m.captured().kind()) * 10 - value(m.piece().kind());
            }
            s += pst(m.piece(), m.tr(), m.tc());
            s += profile.zoneBonus(XiangqiEngine.ROWS, m.tr(), m.tc()) / 10;
            return s;
        });
    }

    /** α-β 负极大：从 color 视角给分。 */
    private int negamax(XiangqiEngine x, StoneColor color, int depth, int alpha, int beta) {
        if (depth == 0) {
            return evaluate(x, color);
        }
        List<Move> cands = x.legalMoves(color);
        if (cands.isEmpty()) {
            return -100000 - depth;   // 被将死/困毙
        }
        cands.sort(Comparator.comparingInt((Move m) ->
                m.captured() != null ? value(m.captured().kind()) : 0).reversed());
        int best = Integer.MIN_VALUE;
        for (Move m : cands) {
            x.move(m);
            int score;
            try {
                score = -negamax(x, color.opposite(), depth - 1, -beta, -alpha);
            } finally {
                x.undoStep();
            }
            if (score > best) {
                best = score;
                alpha = Math.max(alpha, score);
            }
            if (alpha >= beta) {
                break;
            }
        }
        return best;
    }

    /** 静态评估：color 视角（子力 + 位置）。 */
    private int evaluate(XiangqiEngine x, StoneColor color) {
        int score = 0;
        for (int r = 0; r < XiangqiEngine.ROWS; r++) {
            for (int c = 0; c < XiangqiEngine.COLS; c++) {
                Piece p = x.pieceAt(r, c);
                if (p == null) {
                    continue;
                }
                int v = value(p.kind()) + pst(p, r, c);
                score += p.color() == color ? v : -v;
            }
        }
        return score;
    }

    // ------------------------------------------------------------------
    // 位置分（红方视角的表意，黑方镜像行号）
    // ------------------------------------------------------------------

    private static int pst(Piece p, int r, int c) {
        int rr = p.color() == XiangqiEngine.RED ? r : XiangqiEngine.ROWS - 1 - r;
        return switch (p.kind()) {
            case PAWN -> {
                int v = 10;
                if (rr <= 4) {
                    v += 20;                 // 过河兵
                }
                v += (4 - Math.abs(c - 4)) * 3;   // 中路兵略好
                yield v;
            }
            case KNIGHT -> {
                int v = 4;
                if (c == 0 || c == 8) {
                    v -= 12;                 // 边马腿短
                }
                if (rr <= 4) {
                    v += 10;                 // 活马越活
                }
                yield v;
            }
            case CANNON -> 4 + (c == 4 ? 6 : 0);      // 当头炮
            case ROOK -> 4 + (rr <= 1 ? 12 : 0);      // 深入底线车
            case ADVISOR -> 3;
            case BISHOP -> 3;
            case KING -> (rr >= 7 && c == 4) ? 2 : 0; // 帅坐中宫
        };
    }
}