package org.ligson.chess.mahjong;

/**
 * 向听与进张（AI 的地基）。三路取最小：
 *
 * - 标准：递归抽 面子/搭子/对子，公式 shanten = 8 − 2×面子总数 − 搭子 − 有将；
 * - 七对：6 − 对子数 + max(0, 6 − 种数)（须无副露）；
 * - 国士：13 − 幺九种数 − 幺九有将（须无副露）。
 *
 * 向听 0 = 听牌。进张 = 所有"摸进来能降向听"的张的剩余数之和。
 */
public final class Shanten {

    private Shanten() {
    }

    public static int shanten(int[] counts, int meldCount) {
        int best = stdShanten(counts, meldCount);
        if (meldCount == 0) {
            best = Math.min(best, sevenPairsShanten(counts));
            best = Math.min(best, orphansShanten(counts));
        }
        return best;
    }

    public static int shanten(Hand hand, int meldCount) {
        return shanten(hand.counts(), meldCount);
    }

    static int sevenPairsShanten(int[] counts) {
        int pairs = 0;
        int kinds = 0;
        for (int c : counts) {
            if (c > 0) {
                kinds++;
                if (c >= 2) {
                    pairs++;
                }
            }
        }
        return 6 - pairs + Math.max(0, 6 - kinds);
    }

    static int orphansShanten(int[] counts) {
        int kinds = 0;
        int pair = 0;
        for (int t : Tile.TERMINALS) {
            int c = counts[t];
            if (c > 0) {
                kinds++;
                if (c >= 2) {
                    pair = 1;
                }
            }
        }
        return 13 - kinds - pair;
    }

    // ------------------------------------------------------------------
    // 标准向听
    // ------------------------------------------------------------------

    private static int stdShanten(int[] counts, int meldCount) {
        int[] work = counts.clone();
        int[] best = {8};
        rec(work, meldCount, 0, 0, 0, 0, best);
        return best[0];
    }

    /**
     * @param i       当前牌种
     * @param mentsu  已抽出的暗面子数（副露数单独传）
     * @param taatsu  已抽出的搭子数（含对子当搭）
     * @param hasPair 是否已摘出将牌
     */
    private static void rec(int[] counts, int meldCount, int i, int mentsu, int taatsu,
                            int hasPair, int[] best) {
        // 剪枝上界：剩余牌种全变成搭子也追不上当前最优就收（remainKinds 是高估，安全）
        int remainKinds = 0;
        for (int k = i; k < Tile.KINDS; k++) {
            if (counts[k] > 0) {
                remainKinds++;
            }
        }
        int totalMentsu = mentsu + meldCount;
        int slots = 4 - totalMentsu;
        int optimistic = 8 - 2 * totalMentsu
                - Math.min(taatsu + remainKinds, Math.max(slots, 0))
                - hasPair - (hasPair == 0 ? 1 : 0);
        if (optimistic >= best[0]) {
            return;
        }

        while (i < Tile.KINDS && counts[i] == 0) {
            i++;
        }
        if (i == Tile.KINDS) {
            evaluate(totalMentsu, taatsu, hasPair, best);
            return;
        }

        int c = counts[i];
        // 刻子
        if (c >= 3 && slots > 0) {
            counts[i] -= 3;
            rec(counts, meldCount, i, mentsu + 1, taatsu, hasPair, best);
            counts[i] += 3;
        }
        // 顺子
        if (i < 27 && i % 9 <= 6 && counts[i + 1] > 0 && counts[i + 2] > 0 && slots > 0) {
            counts[i]--;
            counts[i + 1]--;
            counts[i + 2]--;
            rec(counts, meldCount, i, mentsu + 1, taatsu, hasPair, best);
            counts[i]++;
            counts[i + 1]++;
            counts[i + 2]++;
        }
        // 对子当将牌
        if (c >= 2 && hasPair == 0) {
            counts[i] -= 2;
            rec(counts, meldCount, i, mentsu, taatsu, 1, best);
            counts[i] += 2;
        }
        // 对子当搭子（将牌名额留给别处）
        if (c >= 2 && slots > taatsu) {
            counts[i] -= 2;
            rec(counts, meldCount, i, mentsu, taatsu + 1, hasPair, best);
            counts[i] += 2;
        }
        // 搭子：两面/嵌张 (i, i+2)
        if (i < 27 && i % 9 <= 7 && counts[i + 1] > 0 && slots > taatsu) {
            counts[i]--;
            counts[i + 1]--;
            rec(counts, meldCount, i, mentsu, taatsu + 1, hasPair, best);
            counts[i]++;
            counts[i + 1]++;
        }
        if (i < 27 && i % 9 <= 6 && counts[i + 2] > 0 && slots > taatsu) {
            counts[i]--;
            counts[i + 2]--;
            rec(counts, meldCount, i, mentsu, taatsu + 1, hasPair, best);
            counts[i]++;
            counts[i + 2]++;
        }
        // 什么都不取：本张当孤张，继续往后看
        rec(counts, meldCount, i + 1, mentsu, taatsu, hasPair, best);
    }

    private static void evaluate(int totalMentsu, int taatsu, int hasPair, int[] best) {
        int slots = 4 - totalMentsu;
        int t = Math.min(taatsu, Math.max(slots, 0));
        int s = 8 - 2 * totalMentsu - t - hasPair;
        if (s < best[0]) {
            best[0] = s;
        }
    }

    // ------------------------------------------------------------------
    // 进张
    // ------------------------------------------------------------------

    /**
     * 进张权重：所有"摸进来降向听"的张，剩余份数求和。
     *
     * @param visible 场上可见（四家牌河 + 全部副露 + 自家手牌），AI 视角防老千
     */
    public static int ukeire(int[] counts, int meldCount, int[] visible) {
        int base = shanten(counts, meldCount);
        int sum = 0;
        for (int t = 0; t < Tile.KINDS; t++) {
            int used = counts[t] + (visible == null ? 0 : visible[t]);
            if (used >= 4) {
                continue;
            }
            counts[t]++;
            int s = shanten(counts, meldCount);
            counts[t]--;
            if (s < base) {
                sum += 4 - used;
            }
        }
        return sum;
    }
}