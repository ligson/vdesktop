package org.ligson.chess.mahjong;

import java.util.List;

/**
 * 一种拆法：暗张拆成 4 面子 + 1 对子（副露部分由 WinContext 的 melds 提供，
 * 这里只枚举暗张）。七对/国士是不走拆牌枚举的"虚拟拆法"。
 *
 * Set 的 tile 约定：刻子 = 该种牌；顺子 = 最小那张。
 */
public record Decomposition(List<Set> sets, int pair, boolean sevenPairs, boolean orphans) {

    public static final int PUNG = 0;
    public static final int CHOW = 1;

    public record Set(int kind, int tile) {

        public boolean isPung() {
            return kind == PUNG;
        }

        public boolean isChow() {
            return kind == CHOW;
        }
    }

    /** 常规拆法（副露之外全在暗张里）。 */
    public static Decomposition of(List<Set> sets, int pair) {
        return new Decomposition(sets, pair, false, false);
    }

    public static Decomposition virtualSevenPairs() {
        return new Decomposition(List.of(), -1, true, false);
    }

    public static Decomposition virtualOrphans() {
        return new Decomposition(List.of(), -1, false, true);
    }

    /**
     * 暗张里是否全是刻子。碰碰和检测器配合 melds 用：副露的碰/杠天然都是"刻"，
     * 所以只要暗张拆法全刻，整手就是碰碰和（七对/国士虚拟拆法 sets 为空，另行判断）。
     */
    public boolean allPungs() {
        for (Set s : sets) {
            if (!s.isPung()) {
                return false;
            }
        }
        return true;
    }

    /** 含子牌种集合（14 张去重前的全部 tile id 判色用）——检测器直接吃 WinContext。 */
    public List<Integer> pungTiles() {
        return sets.stream().filter(Set::isPung).map(Set::tile).toList();
    }
}