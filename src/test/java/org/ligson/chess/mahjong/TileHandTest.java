package org.ligson.chess.mahjong;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tile / Hand / 拆牌的基础件测试：token 往返、牌型判定、拆法守恒。 */
class TileHandTest {

    @Test
    void tokenRoundTripAllKinds() {
        for (int k = 0; k < Tile.KINDS; k++) {
            String tok = Tile.of(k).token();
            assertEquals(k, Tile.parseId(tok), "token 往返: kind " + k);
            assertEquals(k, Tile.parse(tok).id(), "Tile.parse 往返: kind " + k);
        }
    }

    @Test
    void tokenSpotCheck() {
        assertEquals(0, Tile.parseId("1m"));
        assertEquals(8, Tile.parseId("9m"));
        assertEquals(9, Tile.parseId("1p"));
        assertEquals(17, Tile.parseId("9p"));
        assertEquals(18, Tile.parseId("1s"));
        assertEquals(26, Tile.parseId("9s"));
        assertEquals(27, Tile.parseId("E"));
        assertEquals(30, Tile.parseId("N"));
        assertEquals(31, Tile.parseId("Z"));
        assertEquals(33, Tile.parseId("B"));
        // 工厂与谓词
        assertEquals(0, Tile.m(1).id());
        assertEquals(17, Tile.p(9).id());
        assertEquals(22, Tile.s(5).id());
        assertEquals(Tile.Suit.P, Tile.of(13).suit());
        assertEquals(5, Tile.of(13).rank());
        assertTrue(Tile.of(31).isDragon());
        assertTrue(Tile.of(8).isTerminalOrHonor());
    }

    @Test
    void handBasics() {
        Hand h = Hand.parse("1m", "5m", "5m", "9p", "Z", "Z", "Z", "B");
        assertEquals(8, h.total());
        assertEquals(5, h.distinct());
        assertEquals(3, h.count(Tile.parseId("Z")));
        assertEquals(1, h.count(Tile.parseId("9p")));
        h.remove(Tile.parseId("Z"));
        h.remove(Tile.parseId("B"));
        h.remove(Tile.parseId("B"));                    // 下限保护：0 不再减
        assertEquals(6, h.total());
        assertTrue(h.kinds().containsAll(List.of(
                Tile.parseId("1m"), Tile.parseId("5m"), Tile.parseId("9p"), Tile.parseId("Z"))));
    }

    @Test
    void sevenPairsAndOrphans() {
        Hand pairs = Hand.parse("5m", "5m", "8m", "8m", "3p", "3p",
                "6p", "6p", "9p", "9p", "2s", "2s", "2m", "2m");
        assertTrue(pairs.isSevenPairs());
        assertFalse(pairs.isThirteenOrphans());

        Hand orphans = Hand.parse("1m", "9m", "1p", "9p", "1s", "9s",
                "E", "S", "W", "N", "Z", "F", "B", "B");
        assertTrue(orphans.isThirteenOrphans());
        assertFalse(orphans.isSevenPairs());

        // 14 张但 6 对 + 2 单 → 都不是
        Hand mixed = Hand.parse("5m", "5m", "8m", "8m", "3p", "3p",
                "6p", "6p", "9p", "9p", "2s", "2s", "2m", "5p");
        assertFalse(mixed.isSevenPairs());
        assertFalse(mixed.isThirteenOrphans());
    }

    @Test
    void decomposeConservesTiles() {
        // 清龙平和手（14 张）：每种拆法恰好 4 面子 + 1 将，吃满全部张数
        int[] c = Hand.parse("1p", "2p", "3p", "4p", "5p", "6p", "7p", "8p", "9p",
                "2p", "3p", "4p", "5p").counts();
        c[Tile.parseId("5p")]++;
        List<Decomposition> decomps = new Hand(c).decompose();
        assertFalse(decomps.isEmpty());
        int[] zeros = new int[Tile.KINDS];
        for (Decomposition d : decomps) {
            assertEquals(4, d.sets().size());
            assertTrue(d.pair() >= 0);
            int[] left = c.clone();
            for (Decomposition.Set s : d.sets()) {
                if (s.isPung()) {
                    left[s.tile()] -= 3;
                } else {
                    left[s.tile()]--;
                    left[s.tile() + 1]--;
                    left[s.tile() + 2]--;
                }
            }
            left[d.pair()] -= 2;
            assertArrayEquals(zeros, left);
        }
    }
}