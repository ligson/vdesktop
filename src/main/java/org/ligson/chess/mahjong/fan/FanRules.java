package org.ligson.chess.mahjong.fan;

import org.ligson.chess.mahjong.Decomposition;
import org.ligson.chess.mahjong.Meld;
import org.ligson.chess.mahjong.Tile;
import org.ligson.chess.mahjong.WinContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * M1 番种表（★~28 条核心 + 小检测器全上）+ 排除表。
 * 数据行集中在这里，核对规则书改一行即可（详设 §12 旋钮表）。
 *
 * 表序 = 同分排除时的稳定序（大的在前）。
 */
public final class FanRules {

    private FanRules() {
    }

    // ------------------------------------------------------------------
    // 表
    // ------------------------------------------------------------------

    public static final List<FanRule> ALL = List.of(
            // ---- 88 ----
            FanRule.once("daisixi", "大四喜", 88, (c, d) ->
                    windPungs(c, d) == 4 ? 1 : 0),   // 将牌任意（MCR：风将归小四喜）
            FanRule.once("dasanyuan", "大三元", 88, (c, d) ->
                    dragonPungs(c, d) == 3 ? 1 : 0),
            FanRule.once("luyise", "绿一色", 88, (c, d) ->
                    c.allTiles(FanRules::isGreen) ? 1 : 0),
            FanRule.once("jiulian", "九莲宝灯", 88, FanRules::nineGates),
            FanRule.once("sigang", "四杠", 88, (c, d) ->
                    kongs(c) == 4 && d.pair() >= 0 ? 1 : 0),
            FanRule.once("guoshi", "国士无双", 88, (c, d) -> d.orphans() ? 1 : 0),
            FanRule.once("qinglaotou", "清老头", 88, (c, d) ->
                    c.allTiles(t -> Tile.of(t).isTerminalOrHonor())
                            && !d.sevenPairs() && !d.orphans() && d.allPungs() ? 1 : 0),
            // ---- 64 ----
            FanRule.once("sixianke", "四暗刻", 64, (c, d) -> concealedPungs(d) == 4 ? 1 : 0),
            FanRule.once("xiaosixi", "小四喜", 64, (c, d) ->
                    windPungs(c, d) == 3 && isWind(d.pair()) ? 1 : 0),
            FanRule.once("xiaosanyuan", "小三元", 64, (c, d) ->
                    dragonPungs(c, d) == 2 && isDragon(d.pair()) ? 1 : 0),
            FanRule.once("ziyise", "字一色", 64, (c, d) ->
                    numberSuits(c) == 0 ? 1 : 0),
            // ---- 24 ----
            FanRule.once("qingyise", "清一色", 24, (c, d) ->
                    Integer.bitCount(numberSuits(c)) == 1 && !hasHonor(c) ? 1 : 0),
            FanRule.once("qidui", "七对", 24, (c, d) -> d.sevenPairs() ? 1 : 0),
            FanRule.once("quanda", "全大", 24, (c, d) -> c.allTiles(t -> rankIn(t, 7, 9)) ? 1 : 0),
            FanRule.once("quanzhong", "全中", 24, (c, d) -> c.allTiles(t -> rankIn(t, 4, 6)) ? 1 : 0),
            FanRule.once("quanxiao", "全小", 24, (c, d) -> c.allTiles(t -> rankIn(t, 1, 3)) ? 1 : 0),
            FanRule.once("quanshuangke", "全双刻", 24, (c, d) -> {
                if (!d.allPungs()) {
                    return 0;                                    // 四组皆刻
                }
                if (d.pair() < 0 || d.pair() >= 27 || (d.pair() % 9) % 2 != 1) {
                    return 0;                                    // 2468 数牌将（门内秩索引为奇）
                }
                for (int t : pungTiles(c, d)) {
                    if (t >= 27 || (t % 9) % 2 != 1) {
                        return 0;                                // 2468 数牌刻
                    }
                }
                return 1;
            }),
            FanRule.once("quanqiuren", "全求人", 24, (c, d) -> {
                if (c.selfDrawn() || c.melds().size() != 4 || d.pair() != c.winTile()) {
                    return 0;
                }
                for (Meld m : c.melds()) {
                    if (m.isConcealed()) {
                        return 0;                                // 暗杠破全求人
                    }
                }
                return 1;
            }),
            // ---- 16 ----
            FanRule.once("qinglong", "清龙", 16, (c, d) -> pureStraight(d) ? 1 : 0),
            // ---- 12 ----
            FanRule.once("sanfengke", "三风刻", 12, (c, d) -> windPungs(c, d) == 3 ? 1 : 0),
            FanRule.once("sananjianke", "三暗刻", 12, (c, d) -> concealedPungs(d) == 3 ? 1 : 0),
            FanRule.once("quandaiwu", "全带五", 12, (c, d) -> {
                if (d.pair() < 0 || Tile.of(d.pair()).rank() != 5) {
                    return 0;
                }
                for (Decomposition.Set s :decSets(c, d)) {
                    if (!hasFive(s)) {
                        return 0;
                    }
                }
                return 1;
            }),
            // ---- 8 ----
            FanRule.once("hualong", "花龙", 8, (c, d) -> mixedStraight(d) ? 1 : 0),
            FanRule.once("gangshangkaihua", "杠上开花", 8, (c, d) -> c.kongFlower() ? 1 : 0),
            // ---- 6 ----
            FanRule.once("pengpenghe", "碰碰和", 6, (c, d) ->
                    !d.sevenPairs() && !d.orphans() && d.allPungs() ? 1 : 0),
            FanRule.once("hunyise", "混一色", 6, (c, d) ->
                    Integer.bitCount(numberSuits(c)) == 1 && hasHonor(c) ? 1 : 0),
            // ---- 4 ----
            FanRule.each("shuangtongke", "双同刻", 4, 3, FanRules::countTongKe),
            FanRule.each("siguiyi", "四归一", 1, 4, (c, d) -> {
                int n = 0;
                for (int i = 0; i < Tile.KINDS; i++) {
                    if (ownCount(c, i) == 4) {
                        n++;
                    }
                }
                return n;
            }),
            // ---- 2 ----
            FanRule.once("quanfengke", "圈风刻", 2, (c, d) ->
                    hasPung(c, d, c.prevailingWind()) ? 1 : 0),
            FanRule.once("menfengke", "门风刻", 2, (c, d) ->
                    hasPung(c, d, c.seatWind()) ? 1 : 0),
            FanRule.once("pinghu", "平和", 2, (c, d) -> {
                if (d.pair() < 0 || d.pair() >= 27) {
                    return 0;
                }
                for (Decomposition.Set s :decSets(c, d)) {
                    if (!s.isChow()) {
                        return 0;
                    }
                }
                return 1;
            }),
            FanRule.once("menqianqing", "门前清", 2, (c, d) -> {
                for (Meld m : c.melds()) {
                    if (!m.isConcealed()) {
                        return 0;
                    }
                }
                return 1;
            }),
            FanRule.once("shuanganjianke", "双暗刻", 2, (c, d) -> concealedPungs(d) == 2 ? 1 : 0),
            FanRule.each("jiankeZ", "箭刻·中", 2, 1, (c, d) -> hasPung(c, d, Tile.DRAGON_Z) ? 1 : 0),
            FanRule.each("jiankeF", "箭刻·發", 2, 1, (c, d) -> hasPung(c, d, Tile.DRAGON_F) ? 1 : 0),
            FanRule.each("jiankeB", "箭刻·白", 2, 1, (c, d) -> hasPung(c, d, Tile.DRAGON_B) ? 1 : 0),
            FanRule.each("angang", "暗杠", 2, 4, (c, d) -> {
                int n = 0;
                for (Meld m : c.melds()) {
                    if (m.isConcealed()) {
                        n++;
                    }
                }
                return n;
            }),
            // ---- 1 ----
            FanRule.once("zimo", "自摸", 1, (c, d) -> c.selfDrawn() ? 1 : 0),
            FanRule.once("miaoshouhuichun", "妙手回春", 1, (c, d) -> c.firstDraw() ? 1 : 0),
            FanRule.once("haidilaoyue", "海底捞月", 1, (c, d) -> c.seaBottom() ? 1 : 0),
            FanRule.once("qianggang", "抢杠", 1, (c, d) -> c.robbedKong() ? 1 : 0),
            FanRule.once("wuzi", "无字", 1, (c, d) -> hasHonor(c) ? 0 : 1),
            FanRule.each("yaojiuke", "幺九刻", 1, 6, (c, d) -> {
                int n = 0;
                for (int t : pungTiles(c, d)) {
                    if (Tile.of(t).isNumber() && (Tile.of(t).rank() == 1 || Tile.of(t).rank() == 9)) {
                        n++;
                    }
                }
                return n;
            }),
            FanRule.each("yibangao", "一般高", 1, 2, FanRules::countYibanGao),
            FanRule.each("xixiangfeng", "喜相逢", 1, 4, FanRules::countXiXiangFeng),
            FanRule.each("lianliu", "连六", 1, 2, FanRules::countLianLiu),
            FanRule.once("bianzhang", "边张", 1, (c, d) -> waitType(c, d) == 3 ? 1 : 0),
            FanRule.once("kanzhang", "坎张", 1, (c, d) -> waitType(c, d) == 2 ? 1 : 0),
            FanRule.once("danzhiao", "单钓将", 1, (c, d) -> waitType(c, d) == 1 ? 1 : 0));

    // ------------------------------------------------------------------
    // 排除表（详设 §6.2 "关键排除"列；闭包加载时算）
    // ------------------------------------------------------------------

    private static final Map<String, Set<String>> IMPLIES = buildImplications();

    private static Map<String, Set<String>> buildImplications() {
        Map<String, Set<String>> m = new LinkedHashMap<>();
        m.put("daisixi", Set.of("xiaosixi", "sanfengke", "pengpenghe", "quanfengke", "menfengke"));
        m.put("dasanyuan", Set.of("xiaosanyuan", "jiankeZ", "jiankeF", "jiankeB"));
        m.put("luyise", Set.of("pengpenghe", "wuzi"));
        m.put("jiulian", Set.of("qingyise", "qinglong", "wuzi", "menqianqing"));
        m.put("sigang", Set.of("pengpenghe", "danzhiao"));
        m.put("qinglaotou", Set.of("pengpenghe", "danzhiao"));
        m.put("sixianke", Set.of("pengpenghe", "sananjianke", "shuanganjianke", "menqianqing"));
        m.put("xiaosixi", Set.of("sanfengke", "quanfengke", "menfengke"));
        m.put("xiaosanyuan", Set.of("jiankeZ", "jiankeF", "jiankeB"));
        m.put("ziyise", Set.of("pengpenghe"));
        m.put("qingyise", Set.of("wuzi"));
        m.put("qidui", Set.of("danzhiao", "menqianqing"));
        m.put("quanzhong", Set.of("pinghu"));
        m.put("quanshuangke", Set.of("pengpenghe", "shuangtongke"));
        m.put("quanqiuren", Set.of("danzhiao"));
        m.put("qinglong", Set.of("lianliu"));
        m.put("sanfengke", Set.of("quanfengke", "menfengke"));
        m.put("sananjianke", Set.of("shuanganjianke"));
        m.put("quandaiwu", Set.of("pinghu"));
        m.put("hualong", Set.of("lianliu"));
        m.put("gangshangkaihua", Set.of("zimo"));
        m.put("miaoshouhuichun", Set.of("zimo"));
        m.put("pinghu", Set.of("wuzi"));
        return m;
    }

    private static final Map<String, Integer> INDEX = buildIndex();

    private static Map<String, Integer> buildIndex() {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < ALL.size(); i++) {
            m.put(ALL.get(i).id(), i);
        }
        return m;
    }

    private static final Map<String, Set<String>> CLOSURES = buildClosures();

    private static Map<String, Set<String>> buildClosures() {
        Map<String, Set<String>> out = new HashMap<>();
        for (FanRule r : ALL) {
            out.put(r.id(), closure(r.id(), new HashSet<>()));
        }
        return out;
    }

    private static Set<String> closure(String id, Set<String> guard) {
        if (!guard.add(id)) {
            return Set.of();   // 环保护（表是 DAG，走不到）
        }
        Set<String> out = new HashSet<>();
        out.add(id);
        for (String imp : IMPLIES.getOrDefault(id, Set.of())) {
            out.add(imp);
            out.addAll(closure(imp, guard));
        }
        guard.remove(id);
        return Set.copyOf(out);
    }

    public static int index(String id) {
        return INDEX.getOrDefault(id, ALL.size());
    }

    /** 保留某番时移除的集合（含自身）。 */
    public static Set<String> closureOf(String id) {
        return CLOSURES.get(id);
    }

    // ------------------------------------------------------------------
    // 检测器公用件
    // ------------------------------------------------------------------

    /** 暗张拆法的面子 + 副露（副露全按刻看）。 */
    private static List<Decomposition.Set> decSets(WinContext ctx, Decomposition dec) {
        List<Decomposition.Set> out = new ArrayList<>(dec.sets());
        for (Meld m : ctx.melds()) {
            out.add(new Decomposition.Set(Decomposition.PUNG, m.tile()));
        }
        return out;
    }

    private static List<Integer> pungTiles(WinContext ctx, Decomposition dec) {
        List<Integer> out = new ArrayList<>();
        for (Decomposition.Set s :dec.sets()) {
            if (s.isPung()) {
                out.add(s.tile());
            }
        }
        for (Meld m : ctx.melds()) {
            out.add(m.tile());
        }
        return out;
    }

    /** 暗张部分（dec.sets）里的刻子数 = 暗刻数。 */
    private static int concealedPungs(Decomposition dec) {
        int n = 0;
        for (Decomposition.Set s :dec.sets()) {
            if (s.isPung()) {
                n++;
            }
        }
        return n;
    }

    private static boolean hasPung(WinContext ctx, Decomposition dec, int tile) {
        for (int t : pungTiles(ctx, dec)) {
            if (t == tile) {
                return true;
            }
        }
        return false;
    }

    private static int windPungs(WinContext ctx, Decomposition dec) {
        int n = 0;
        for (int t : pungTiles(ctx, dec)) {
            if (Tile.of(t).isWind()) {
                n++;
            }
        }
        return n;
    }

    private static int dragonPungs(WinContext ctx, Decomposition dec) {
        int n = 0;
        for (int t : pungTiles(ctx, dec)) {
            if (Tile.of(t).isDragon()) {
                n++;
            }
        }
        return n;
    }

    private static int kongs(WinContext ctx) {
        int n = 0;
        for (Meld m : ctx.melds()) {
            if (m.isKong()) {
                n++;
            }
        }
        return n;
    }

    /** 手中出现的数牌门 bitmask（bit0 万 bit1 筒 bit2 索）。 */
    private static int numberSuits(WinContext ctx) {
        int mask = 0;
        for (int i = 0; i < 27; i++) {
            if (kindPresent(ctx, i)) {
                mask |= 1 << (i / 9);
            }
        }
        return mask;
    }

    private static boolean hasHonor(WinContext ctx) {
        for (int i = 27; i < Tile.KINDS; i++) {
            if (kindPresent(ctx, i)) {
                return true;
            }
        }
        return false;
    }

    private static boolean kindPresent(WinContext ctx, int t) {
        if (ctx.concealed()[t] > 0) {
            return true;
        }
        for (Meld m : ctx.melds()) {
            if (m.tile() == t) {
                return true;
            }
        }
        return false;
    }

    /** 自家持有的第 i 种张数（暗张 + 自家副露取走的部分；暗杠全算）。 */
    private static int ownCount(WinContext ctx, int i) {
        int n = ctx.concealed()[i];
        for (Meld m : ctx.melds()) {
            if (m.tile() == i) {
                n += m.isConcealed() ? 4 : 3;
            }
        }
        return n;
    }

    private static boolean isWind(int tile) {
        return tile >= 0 && Tile.of(tile).isWind();
    }

    private static boolean isDragon(int tile) {
        return tile >= 0 && Tile.of(tile).isDragon();
    }

    private static boolean rankIn(int tile, int lo, int hi) {
        return Tile.of(tile).isNumber() && Tile.of(tile).rank() >= lo && Tile.of(tile).rank() <= hi;
    }

    /** 绿一色张集：23468索 + 468万 + 發（旋钮 11）。 */
    private static boolean isGreen(int t) {
        return t == 3 || t == 5 || t == 7                    // 468万
                || t == 19 || t == 20 || t == 21 || t == 23 || t == 25   // 23468索
                || t == Tile.DRAGON_F;
    }

    /** 九莲：无副露、全同门、和牌 14 张各秩 >= 112345678999 骨架（余 2 张任意）。 */
    private static int nineGates(WinContext ctx, Decomposition dec) {
        if (!ctx.melds().isEmpty()) {
            return 0;
        }
        int suit = -1;
        for (int i = 0; i < 27; i++) {
            if (ctx.concealed()[i] > 0) {
                if (suit < 0) {
                    suit = i / 9;
                } else if (i / 9 != suit) {
                    return 0;
                }
            }
        }
        if (suit < 0) {
            return 0;
        }
        int[] base = {2, 1, 1, 1, 1, 1, 1, 1, 3};   // 112345678999（12 张）
        for (int r = 0; r < 9; r++) {
            if (ctx.concealed()[suit * 9 + r] < base[r]) {
                return 0;
            }
        }
        return 1;
    }

    private static boolean hasFive(Decomposition.Set s) {
        if (s.isPung()) {
            return Tile.of(s.tile()).rank() == 5;
        }
        int r = Tile.of(s.tile()).rank();
        return r >= 3 && r <= 5;   // 345 / 456 / 567 含 5
    }

    /** 清龙：同门 123+456+789 三顺。 */
    private static boolean pureStraight(Decomposition dec) {
        for (int suit = 0; suit < 3; suit++) {
            int base = suit * 9;
            boolean a = false, b = false, c = false;
            for (Decomposition.Set s :dec.sets()) {
                if (s.isChow() && s.tile() == base) {
                    a = true;
                } else if (s.isChow() && s.tile() == base + 3) {
                    b = true;
                } else if (s.isChow() && s.tile() == base + 6) {
                    c = true;
                }
            }
            if (a && b && c) {
                return true;
            }
        }
        return false;
    }

    /** 花龙：123/456/789 分属三门。 */
    private static boolean mixedStraight(Decomposition dec) {
        int[] suitMask = new int[3];   // 起点秩 1/4/7 各出现在哪些门
        for (Decomposition.Set s :dec.sets()) {
            if (!s.isChow()) {
                continue;
            }
            int r = Tile.of(s.tile()).rank();
            if (r == 1 || r == 4 || r == 7) {
                suitMask[(r - 1) / 3] |= 1 << (s.tile() / 9);
            }
        }
        // 三个起点秩各恰好一见、三门互异 <=> 各 mask 单 bit 且并集为 111
        return (suitMask[0] | suitMask[1] | suitMask[2]) == 0b111
                && Integer.bitCount(suitMask[0]) == 1
                && Integer.bitCount(suitMask[1]) == 1
                && Integer.bitCount(suitMask[2]) == 1;
    }

    /** 双同刻：同秩异门刻子的对数。 */
    private static int countTongKe(WinContext ctx, Decomposition dec) {
        List<Integer> pungs = new ArrayList<>();
        for (int t : pungTiles(ctx, dec)) {
            if (Tile.of(t).isNumber()) {
                pungs.add(t);
            }
        }
        int n = 0;
        for (int i = 0; i < pungs.size(); i++) {
            for (int j = i + 1; j < pungs.size(); j++) {
                int a = pungs.get(i);
                int b = pungs.get(j);
                if (a % 9 == b % 9 && a / 9 != b / 9) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 一般高：同门两同顺的对数。 */
    private static int countYibanGao(WinContext ctx, Decomposition dec) {
        Map<Integer, Integer> byTile = new HashMap<>();
        for (Decomposition.Set s :dec.sets()) {
            if (s.isChow()) {
                byTile.merge(s.tile(), 1, Integer::sum);
            }
        }
        int n = 0;
        for (int c : byTile.values()) {
            n += c / 2;
        }
        return n;
    }

    /** 喜相逢：同秩异门两同顺的对数。 */
    private static int countXiXiangFeng(WinContext ctx, Decomposition dec) {
        Map<Integer, List<Integer>> byRank = new HashMap<>();   // 起点秩 -> 门列表
        for (Decomposition.Set s :dec.sets()) {
            if (s.isChow()) {
                byRank.computeIfAbsent(Tile.of(s.tile()).rank(), k -> new ArrayList<>()).add(s.tile() / 9);
            }
        }
        int n = 0;
        for (List<Integer> suits : byRank.values()) {
            for (int i = 0; i < suits.size(); i++) {
                for (int j = i + 1; j < suits.size(); j++) {
                    if (!suits.get(i).equals(suits.get(j))) {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    /** 连六：同门 123+456 或 456+789 的对数。 */
    private static int countLianLiu(WinContext ctx, Decomposition dec) {
        boolean[][] chow = new boolean[3][7];   // 门 -> 起点秩1..7
        for (Decomposition.Set s :dec.sets()) {
            if (s.isChow()) {
                chow[s.tile() / 9][Tile.of(s.tile()).rank() - 1] = true;
            }
        }
        int n = 0;
        for (int suit = 0; suit < 3; suit++) {
            if (chow[suit][0] && chow[suit][3]) {
                n++;
            }
            if (chow[suit][3] && chow[suit][6]) {
                n++;
            }
        }
        return n;
    }

    /** 和牌张的听型：1 单钓 / 2 坎张 / 3 边张 / 0 无听番（七对国士不计）。 */
    private static int waitType(WinContext ctx, Decomposition dec) {
        if (dec.sevenPairs() || dec.orphans()) {
            return 0;
        }
        int w = ctx.winTile();
        if (dec.pair() == w) {
            return 1;
        }
        for (Decomposition.Set s :dec.sets()) {
            if (s.isChow() && w >= s.tile() && w <= s.tile() + 2) {
                if (w == s.tile() + 1) {
                    return 2;                                   // 嵌张
                }
                int r = Tile.of(w).rank();
                if ((w == s.tile() && r == 7) || (w == s.tile() + 2 && r == 3)) {
                    return 3;                                   // 边张
                }
                return 0;                                       // 两面/边上无番
            }
        }
        return 0;
    }
}