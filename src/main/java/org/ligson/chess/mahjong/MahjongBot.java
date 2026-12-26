package org.ligson.chess.mahjong;

import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.List;
import java.util.Random;

/**
 * 三档麻将 AI（一个类三个档）：
 *
 * - 初级：牌效分主导（中张留、孤张/幺九先打）+ 15% 手气抖动；鸣牌 杠50%/碰30%；
 * - 中级：(向听, −进张) 贪心；鸣牌要求向听严格下降；
 * - 高级：中级 + 终盘防守（墙 < 20 时按可见张算安全度，人类胜率上调防守系数）。
 *
 * 三档都能和必和（旋钮 15）。信息只吃引擎公开访问器，不看墙内容/他家手牌。
 */
public class MahjongBot implements MahjongAi {

    private final AiLevel level;
    private final Profile profile;
    private final Random rnd = new Random();

    public MahjongBot(AiLevel level, Profile profile) {
        this.level = level;
        this.profile = profile;
    }

    @Override
    public Stone nextMove(org.ligson.chess.core.GameEngine engine, StoneColor color) {
        throw new UnsupportedOperationException("麻将由面板驱动，AI 只选不放");
    }

    // ------------------------------------------------------------------
    // 出牌
    // ------------------------------------------------------------------

    @Override
    public int decideDiscard(MahjongEngine engine, int seat) {
        int[] hand = engine.counts(seat).clone();
        int meldCount = engine.melds(seat).size();
        int[] visible = visibleTiles(engine, seat);

        int best = -1;
        long bestKey = Long.MAX_VALUE;
        for (int t = 0; t < Tile.KINDS; t++) {
            if (hand[t] == 0) {
                continue;
            }
            hand[t]--;
            long key;
            if (level == AiLevel.BEGINNER) {
                // 留分高的留下 -> 打留分最低的；15% 上下的手气抖动
                key = -keepScore(hand, t) * 10L + rnd.nextInt(10);
            } else {
                int s = Shanten.shanten(hand, meldCount);
                int u = Shanten.ukeire(hand, meldCount, visible);
                int safety = 0;
                if (level == AiLevel.ADVANCED && engine.wallRemaining() < 20) {
                    safety = (int) Math.round(visible[t] * profile.defenseWeight());
                }
                key = ((long) s << 40) | ((long) (-(u + safety) + 64) << 20) | (64 - keepScore(hand, t));
            }
            hand[t]++;
            if (key < bestKey) {
                bestKey = key;
                best = t;
            }
        }
        return best;
    }

    /** 张的"留守价值"：对/刻加成 + 中张优于幺九。初级主导，也是平票兜底。 */
    private static int keepScore(int[] hand, int t) {
        int base;
        Tile tile = Tile.of(t);
        if (!tile.isNumber()) {
            base = 1;
        } else {
            base = switch (tile.rank()) {
                case 5 -> 5;
                case 4, 6 -> 4;
                case 3, 7 -> 3;
                case 2, 8 -> 2;
                default -> 1;
            };
        }
        return base + 3 * (hand[t] - 1);
    }

    /** 场上可见张（四家牌河 + 全部副露；他家暗杠按 2 张算）。 */
    private static int[] visibleTiles(MahjongEngine engine, int seat) {
        int[] vis = new int[Tile.KINDS];
        for (int s = 0; s < 4; s++) {
            for (int t : engine.river(s)) {
                vis[t]++;
            }
            for (Meld m : engine.melds(s)) {
                if (m.isConcealed() && s != seat) {
                    vis[m.tile()] += 2;
                } else {
                    vis[m.tile()] += m.isKong() ? 4 : 3;
                }
            }
        }
        return vis;
    }

    // ------------------------------------------------------------------
    // 鸣牌
    // ------------------------------------------------------------------

    @Override
    public MahjongEngine.Claim decideClaim(MahjongEngine engine, int seat,
                                           List<MahjongEngine.Claim> options) {
        if (options.contains(MahjongEngine.Claim.WIN)) {
            return MahjongEngine.Claim.WIN;
        }
        int t = engine.lastDiscardTile();
        int[] hand = engine.counts(seat);
        int meldCount = engine.melds(seat).size();
        int before = Shanten.shanten(hand, meldCount);

        if (options.contains(MahjongEngine.Claim.KONG_OPEN)) {
            int[] after = hand.clone();
            after[t] -= 3;
            int sa = Shanten.shanten(after, meldCount + 1);
            boolean take = switch (level) {
                case BEGINNER -> rnd.nextDouble() < 0.5;
                case INTERMEDIATE -> sa < before;
                case ADVANCED -> sa <= before;
            };
            if (take) {
                return MahjongEngine.Claim.KONG_OPEN;
            }
        }
        if (options.contains(MahjongEngine.Claim.PON)) {
            int[] after = hand.clone();
            after[t] -= 2;
            int sa = Shanten.shanten(after, meldCount + 1);
            boolean take = switch (level) {
                case BEGINNER -> rnd.nextDouble() < 0.3;
                case INTERMEDIATE -> sa < before;
                case ADVANCED -> sa <= before;
            };
            if (take) {
                return MahjongEngine.Claim.PON;
            }
        }
        return null;   // 过
    }

    // ------------------------------------------------------------------
    // 自己回合（自摸/杠）
    // ------------------------------------------------------------------

    @Override
    public MahjongEngine.OwnOption decideOwn(MahjongEngine engine, int seat,
                                             List<MahjongEngine.OwnOption> options) {
        for (MahjongEngine.OwnOption o : options) {
            if (o.kind() == MahjongEngine.Move.TSUMO) {
                return o;   // 三档都能和必和
            }
        }
        int[] hand = engine.counts(seat);
        int meldCount = engine.melds(seat).size();
        int before = Shanten.shanten(hand, meldCount);
        for (MahjongEngine.OwnOption o : options) {
            int[] after = hand.clone();
            after[o.tile()] -= o.kind() == MahjongEngine.Move.KONG_CLOSED ? 4 : 1;
            int sa = Shanten.shanten(after, meldCount + 1);
            boolean take = switch (level) {
                case BEGINNER -> rnd.nextDouble() < 0.5;
                default -> sa <= before;
            };
            if (take) {
                return o;
            }
        }
        return null;   // 直接出牌
    }
}