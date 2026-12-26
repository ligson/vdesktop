package org.ligson.chess.mahjong;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 向听数：完整 -1 / 听牌 0 / 一向听 1，全部 jshell 探针 + 手算双确认。 */
class ShantenTest {

    private static int sh(String[] tiles, String win) {
        int[] c = Hand.parse(tiles).counts();
        if (win != null) {
            c[Tile.parseId(win)]++;
        }
        return Shanten.shanten(c, 0);
    }

    @Test
    void completeHandIsMinusOne() {
        // 123 456 789 筒 + 234 筒 + 55 将
        assertEquals(-1, sh(new String[]{"1p", "2p", "3p", "4p", "5p", "6p", "7p", "8p", "9p",
                "2p", "3p", "4p", "5p"}, "5p"));
        // 七对完整
        assertEquals(-1, sh(new String[]{"5m", "5m", "8m", "8m", "3p", "3p",
                "6p", "6p", "9p", "9p", "2s", "2s", "2m"}, "2m"));
    }

    @Test
    void tenpaiIsZero() {
        // 标准：3 面子 + 123 筒 + 钓 5 筒
        assertEquals(0, sh(new String[]{"1m", "2m", "3m", "4m", "5m", "6m", "7m", "8m", "9m",
                "1p", "2p", "3p", "5p"}, null));
        // 七对听（6 对）
        assertEquals(0, sh(new String[]{"5m", "5m", "8m", "8m", "3p", "3p",
                "6p", "6p", "9p", "9p", "2s", "2s", "2m"}, null));
        // 国士听（12 门 + 發对，等白）
        assertEquals(0, sh(new String[]{"1m", "9m", "1p", "9p", "1s", "9s",
                "E", "S", "W", "N", "Z", "F", "F"}, null));
        // 国士十三幺听（13 门无对）
        assertEquals(0, sh(new String[]{"1m", "9m", "1p", "9p", "1s", "9s",
                "E", "S", "W", "N", "Z", "F", "B"}, null));
        // 双碰听
        assertEquals(0, sh(new String[]{"1m", "2m", "3m", "4m", "5m", "6m", "7m", "8m", "9m",
                "1p", "1p", "5p", "5p"}, null));
    }

    @Test
    void oneShanten() {
        // 3 面子 + 99 将 + 13 筒坎张搭 + 55（1 向听）
        assertEquals(1, sh(new String[]{"1m", "2m", "3m", "4m", "5m", "6m", "7m",
                "9m", "9m", "1p", "3p", "5p", "5p"}, null));
        // 22/33 搭桥型散牌（1 向听）
        assertEquals(1, sh(new String[]{"2m", "3m", "5p", "6p", "7s", "8s",
                "1p", "1p", "9s", "9s", "Z", "Z", "4m"}, null));
    }

    @Test
    void scatteredOddTiles() {
        // 13 张全奇数单张：0 面子 0 将，块位吃满 → 8 − 4 = 4 向听
        assertEquals(4, sh(new String[]{"1m", "3m", "5m", "7m", "9m",
                "1p", "3p", "5p", "7p", "9p", "1s", "3s", "5s"}, null));
    }

    @Test
    void ukeireCountsWinningTilesMinusVisible() {
        int[] c = Hand.parse(new String[]{"1m", "2m", "3m", "4m", "5m", "6m", "7m", "8m", "9m",
                "1p", "2p", "3p", "5p"}).counts();
        int[] none = new int[Tile.KINDS];
        assertEquals(3, Shanten.ukeire(c, 0, none));   // 5 筒 × 3 张可和
        none[Tile.parseId("5p")] = 3;
        assertEquals(0, Shanten.ukeire(c, 0, none));   // 全见 → 死听
    }
}