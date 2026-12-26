package org.ligson.chess.mahjong;

import org.ligson.chess.mahjong.Decomposition.Set;

import java.util.ArrayList;
import java.util.List;

/**
 * 拆牌枚举：暗张（3k+2 张）拆成 k 面子 + 1 对子的全部拆法。
 *
 * 递归取"最小的非空牌种"，试刻子/顺子两支，回溯穷举；对子在循环里先摘出来。
 * 实测单手 <= 15 种拆法，µs 级——计番对每种拆法跑全表检测器取最高分。
 */
public final class Decomposer {

    private Decomposer() {
    }

    public static List<Decomposition> decompose(int[] counts) {
        int[] work = counts.clone();
        List<Decomposition> out = new ArrayList<>();
        for (int pair = 0; pair < Tile.KINDS; pair++) {
            if (work[pair] >= 2) {
                work[pair] -= 2;
                recurse(work, pair, new ArrayList<>(), out);
                work[pair] += 2;
            }
        }
        return out;
    }

    private static void recurse(int[] counts, int pair, List<Set> sets, List<Decomposition> out) {
        int i = 0;
        while (i < Tile.KINDS && counts[i] == 0) {
            i++;
        }
        if (i == Tile.KINDS) {
            out.add(Decomposition.of(new ArrayList<>(sets), pair));
            return;
        }
        if (counts[i] >= 3) {
            counts[i] -= 3;
            sets.add(new Set(Decomposition.PUNG, i));
            recurse(counts, pair, sets, out);
            sets.remove(sets.size() - 1);
            counts[i] += 3;
        }
        if (i < 27 && i % 9 <= 6 && counts[i + 1] > 0 && counts[i + 2] > 0) {
            counts[i]--;
            counts[i + 1]--;
            counts[i + 2]--;
            sets.add(new Set(Decomposition.CHOW, i));
            recurse(counts, pair, sets, out);
            sets.remove(sets.size() - 1);
            counts[i]++;
            counts[i + 1]++;
            counts[i + 2]++;
        }
    }
}