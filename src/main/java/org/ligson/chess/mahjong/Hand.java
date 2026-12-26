package org.ligson.chess.mahjong;

import java.util.ArrayList;
import java.util.List;

/**
 * 手牌 = int[34] 计数数组的值对象。引擎的暗张、AI 的候选评估、拆牌枚举共用它。
 * 牌河是 List&lt;Integer&gt;（tile id），副露是 List&lt;Meld&gt;。
 */
public final class Hand {

    private final int[] counts;

    public Hand() {
        counts = new int[Tile.KINDS];
    }

    public Hand(int[] counts) {
        this.counts = counts.clone();
    }

    public Hand(Hand other) {
        this.counts = other.counts.clone();
    }

    public static Hand of(int... tileIds) {
        Hand h = new Hand();
        for (int t : tileIds) {
            h.add(t);
        }
        return h;
    }

    /** "5m 9s E" 形式的便捷构造（测试用）。 */
    public static Hand parse(String... tokens) {
        Hand h = new Hand();
        for (String t : tokens) {
            h.add(Tile.parseId(t));
        }
        return h;
    }

    public int[] counts() {
        return counts;
    }

    public int count(int tile) {
        return counts[tile];
    }

    public void add(int tile) {
        counts[tile]++;
    }

    public void remove(int tile) {
        if (counts[tile] > 0) {
            counts[tile]--;
        }
    }

    public void addAll(int... tiles) {
        for (int t : tiles) {
            add(t);
        }
    }

    public void removeAll(int... tiles) {
        for (int t : tiles) {
            remove(t);
        }
    }

    public int total() {
        int n = 0;
        for (int c : counts) {
            n += c;
        }
        return n;
    }

    /** 种数（<=4 视为同种）。 */
    public int distinct() {
        int n = 0;
        for (int c : counts) {
            if (c > 0) {
                n++;
            }
        }
        return n;
    }

    /** 升序牌种列表。 */
    public List<Integer> kinds() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0) {
                out.add(i);
            }
        }
        return out;
    }

    /** 展开成 tile id 列表（升序，含重复）。 */
    public List<Integer> tiles() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            for (int c = 0; c < counts[i]; c++) {
                out.add(i);
            }
        }
        return out;
    }

    /** 七对：7 种各两张（14 张、无刻无顺）。 */
    public boolean isSevenPairs() {
        if (total() != 14) {
            return false;
        }
        int pairs = 0;
        for (int c : counts) {
            if (c == 2) {
                pairs++;
            } else if (c != 0) {
                return false;
            }
        }
        return pairs == 7;
    }

    /** 国士无双：13 种幺九牌各一 + 其中一种成对。 */
    public boolean isThirteenOrphans() {
        if (total() != 14) {
            return false;
        }
        boolean[] seen = new boolean[Tile.KINDS];
        boolean pair = false;
        for (int i = 0; i < counts.length; i++) {
            int c = counts[i];
            if (c == 0) {
                continue;
            }
            boolean terminal = false;
            for (int t : Tile.TERMINALS) {
                if (t == i) {
                    terminal = true;
                    break;
                }
            }
            if (!terminal || c > 2) {
                return false;
            }
            seen[i] = true;
            if (c == 2) {
                if (pair) {
                    return false;
                }
                pair = true;
            }
        }
        if (!pair) {
            return false;
        }
        for (int t : Tile.TERMINALS) {
            if (!seen[t]) {
                return false;
            }
        }
        return true;
    }

    /** 拆牌枚举（只拆暗张；14 有效张时副露由外部补足，见 FanScorer）。 */
    public List<Decomposition> decompose() {
        return Decomposer.decompose(counts);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < counts.length; i++) {
            for (int c = 0; c < counts[i]; c++) {
                sb.append(Tile.of(i).token()).append(' ');
            }
        }
        return sb.toString().trim();
    }
}