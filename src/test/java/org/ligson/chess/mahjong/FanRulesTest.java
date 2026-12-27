package org.ligson.chess.mahjong;

import org.junit.jupiter.api.Test;
import org.ligson.chess.mahjong.fan.FanScorer;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 番种表锁定测试：11 手牌 jshell 探针 + 手工核算双确认后的总番/命中集。
 * 手牌数据修过三处（A 补第三张發、H 改成 6 对+单张、I 改成真四暗刻），
 * 检测器修过三处（大四喜将牌任意、全双刻门内秩索引 + allPungs、九莲骨架 12 张）。
 */
class FanRulesTest {

    /** concealed 含和张（tsumo/ron 只差旗标）。 */
    private static WinResult score(String[] tiles, String win, boolean tsumo) {
        int[] c = Hand.parse(tiles).counts();
        int w = Tile.parseId(win);
        c[w]++;
        return FanScorer.score(new WinContext(c, List.of(), w, tsumo,
                false, false, false, false, Tile.WIND_E, Tile.WIND_E));
    }

    private static Set<String> ids(WinResult r) {
        return r.fans().stream().map(WinResult.FanHit::id).collect(Collectors.toSet());
    }

    @Test
    void aXiaoSanYuanHunYiSe() {
        WinResult r = score(new String[]{"1p", "1p", "1p", "2p", "3p",
                "Z", "Z", "Z", "F", "F", "F", "B", "B"}, "4p", false);
        assertEquals(85, r.total());            // 小三元64 三暗刻12 混一色6 门前清2 幺九刻1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("xiaosanyuan"));
        assertTrue(hit.contains("sananjianke"));
        assertTrue(hit.contains("hunyise"));
        assertTrue(hit.contains("yaojiuke"));   // 111 筒
        assertTrue(!hit.contains("jiankeZ"));   // 小三元排除
        assertTrue(!hit.contains("jiankeF"));
        assertTrue(!hit.contains("jiankeB"));
    }

    @Test
    void bQingLongPingHu() {
        WinResult r = score(new String[]{"1p", "2p", "3p", "4p", "5p", "6p", "7p", "8p", "9p",
                "2p", "3p", "4p", "5p"}, "5p", false);
        assertEquals(45, r.total());            // 清一色24 清龙16 平和2 门前清2 单钓将1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("qingyise"));
        assertTrue(hit.contains("qinglong"));
        assertTrue(hit.contains("pinghu"));
        assertTrue(!hit.contains("quanshuangke"));   // 回归：全顺拆法曾被空刻子循环误判
        assertTrue(!hit.contains("hualong"));
    }

    @Test
    void cDaSiXiQingLaoTou() {
        WinResult r = score(new String[]{"E", "E", "E", "S", "S", "S",
                "W", "W", "W", "N", "N", "N", "9s"}, "9s", false);
        assertEquals(246, r.total());           // 大四喜88 清老头88 四暗刻64 混一色6
        Set<String> hit = ids(r);
        assertTrue(hit.contains("daisixi"));    // 回归：9s 将（非风将）也曾漏检
        assertTrue(hit.contains("qinglaotou"));
        assertTrue(hit.contains("sixianke"));
        assertTrue(!hit.contains("quanfengke")); // 大四喜排除
        assertTrue(!hit.contains("menfengke"));
        assertTrue(!hit.contains("xiaosixi"));
    }

    @Test
    void dGuoShiWuShuang() {
        WinResult r = score(new String[]{"1m", "9m", "1p", "9p", "1s", "9s",
                "E", "S", "W", "N", "Z", "F", "F"}, "B", false);
        assertEquals(90, r.total());            // 国士88 门前清2
        Set<String> hit = ids(r);
        assertTrue(hit.contains("guoshi"));
        assertTrue(!hit.contains("danzhiao"));  // 国士虚拟拆法不计听番
    }

    @Test
    void eJiuLianBaoDeng() {
        WinResult r = score(new String[]{"1p", "1p", "2p", "3p", "4p", "5p", "6p",
                "7p", "8p", "9p", "9p", "9p", "5p"}, "5p", false);
        assertEquals(91, r.total());            // 九莲88 双暗刻2 幺九刻1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("jiulian"));    // 回归：骨架曾写成 13 张恒漏检
        assertTrue(hit.contains("shuanganjianke"));
        assertTrue(hit.contains("yaojiuke"));   // 999 筒
        assertTrue(!hit.contains("qingyise"));  // 九莲排除
        assertTrue(!hit.contains("menqianqing"));
    }

    @Test
    void fPingHuXiaoPaiRon() {
        WinResult r = score(new String[]{"1m", "2m", "3m", "2m", "3m", "4m",
                "4p", "5p", "6p", "7s", "8s", "9s", "5s"}, "5s", false);
        assertEquals(13, r.total());            // 花龙8 平和2 门前清2 单钓将1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("hualong"));    // 123 万 + 456 筒 + 789 索
        assertTrue(hit.contains("pinghu"));
    }

    @Test
    void gPingHuXiaoPaiTsumo() {
        WinResult r = score(new String[]{"1m", "2m", "3m", "2m", "3m", "4m",
                "4p", "5p", "6p", "7s", "8s", "9s", "5s"}, "5s", true);
        assertEquals(14, r.total());            // 花龙8 平和2 门前清2 自摸1 单钓将1
        assertTrue(ids(r).contains("zimo"));
    }

    @Test
    void hQiDui() {
        WinResult r = score(new String[]{"5m", "5m", "8m", "8m", "3p", "3p",
                "6p", "6p", "9p", "9p", "2s", "2s", "2m"}, "2m", false);
        assertEquals(25, r.total());            // 七对24 无字1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("qidui"));
        assertTrue(!hit.contains("menqianqing")); // 七对排除
        assertTrue(!hit.contains("danzhiao"));
    }

    @Test
    void iSiAnKeShuangTongKe() {
        WinResult r = score(new String[]{"2m", "2m", "2m", "8m", "8m", "8m",
                "5p", "5p", "5p", "2s", "2s", "2s", "5m"}, "5m", false);
        assertEquals(70, r.total());            // 四暗刻64 双同刻4 无字1 单钓将1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("sixianke"));
        assertTrue(hit.contains("shuangtongke"));
        assertTrue(!hit.contains("menqianqing")); // 四暗刻排除
        assertTrue(!hit.contains("shuanganjianke"));
    }

    @Test
    void jQingYiSeQiDui() {
        WinResult r = score(new String[]{"1p", "1p", "3p", "3p", "4p", "4p",
                "6p", "6p", "8p", "8p", "9p", "9p", "5p"}, "5p", false);
        assertEquals(48, r.total());            // 清一色24 七对24
        Set<String> hit = ids(r);
        assertTrue(hit.contains("qingyise"));
        assertTrue(hit.contains("qidui"));
        assertTrue(!hit.contains("wuzi"));      // 清一色排除
    }

    @Test
    void kQuanShuangKe() {
        WinResult r = score(new String[]{"2m", "2m", "2m", "8m", "8m", "8m",
                "4p", "4p", "4p", "6s", "6s", "6s", "2s"}, "2s", false);
        assertEquals(90, r.total());            // 四暗刻64 全双刻24 无字1 单钓将1
        Set<String> hit = ids(r);
        assertTrue(hit.contains("quanshuangke"));
        assertTrue(hit.contains("sixianke"));
        assertTrue(!hit.contains("pengpenghe")); // 全双刻/四暗刻排除
    }

    @Test
    void payoffs() {
        // 自摸 20 番：三家各付 12
        int[] tsumo = WinResult.payoffs(0, 20, true, -1);
        assertArrayEquals(new int[]{36, -12, -12, -12}, tsumo);
        // 点和 20 番、2 家放炮：放炮 20、另两家 12
        int[] ron = WinResult.payoffs(0, 20, false, 2);
        assertArrayEquals(new int[]{44, -12, -20, -12}, ron);
        // 荒牌流局
        assertArrayEquals(new int[]{0, 0, 0, 0}, WinResult.payoffs(-1, 20, true, -1));
        // 四家收支平衡
        for (int[] p : List.of(tsumo, ron)) {
            int sum = 0;
            for (int v : p) {
                sum += v;
            }
            assertEquals(0, sum);
        }
    }

    @Test
    void distinguishesWinningShapeFromEightFanGate() {
        int[] c = Hand.parse("1m", "2m", "3m", "4m", "5m", "6m",
                "7m", "8m", "9m", "2p", "3p", "4p", "5s").counts();
        int win = Tile.parseId("5s");
        c[win]++;
        WinContext ctx = new WinContext(c, List.of(), win, false,
                false, false, false, false, Tile.WIND_E, Tile.WIND_E);
        assertTrue(FanScorer.hasWinningShape(ctx));
        assertTrue(FanScorer.score(ctx).total() >= MahjongEngine.FAN_GATE);
    }
}
