package org.ligson.chess.mahjong;

import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 引擎回归：自对弈每步做三件事——张数守恒（136 张闭环，盖住杠的补牌/闭包）、
 * token 重演往返（活局面 vs restore 复算逐字段相等）、鸣牌/抢杠解析。
 * 另加荒牌流局、碰牌取近、明杠补牌、8 番门槛一致性四个剧本。
 */
class EngineTest {

    static Profile testProfile() {
        return new Profile(Path.of(System.getProperty("java.io.tmpdir"),
                "shoutan-mahjong-test-profile.properties"));
    }

    static MahjongBot bot(AiLevel level) {
        return new MahjongBot(level, testProfile());
    }

    /** 自对弈走一步；返回 false =  already over。 */
    static boolean stepOnce(MahjongEngine e, MahjongAi bot) {
        switch (e.phase()) {
            case WAIT_DRAW -> e.beginTurn();
            case WAIT_DISCARD -> {
                int s = e.turnSeat();
                MahjongEngine.OwnOption o = bot.decideOwn(e, s, e.ownOptions(s));
                if (o == null) {
                    e.discard(bot.decideDiscard(e, s));
                } else {
                    switch (o.kind()) {
                        case TSUMO -> e.tsumoWin();
                        case KONG_CLOSED -> e.declareClosedKong(o.tile());
                        case KONG_ADDED -> e.declareAddedKong(o.tile());
                    }
                }
            }
            case WAIT_CLAIM -> e.resolveClaims(claimDecisions(e, bot));
            case ROB_WINDOW -> e.resolveRob(robDecisions(e, bot));
            case OVER -> {
                return false;
            }
        }
        return true;
    }

    static Map<Integer, MahjongEngine.Claim> claimDecisions(MahjongEngine e, MahjongAi bot) {
        Map<Integer, MahjongEngine.Claim> map = new HashMap<>();
        for (int s = 0; s < 4; s++) {
            if (s == e.lastDiscardSeat()) {
                continue;
            }
            List<MahjongEngine.Claim> opts = e.claimOptions(s);
            if (!opts.isEmpty()) {
                MahjongEngine.Claim c = bot.decideClaim(e, s, opts);
                if (c != null) {
                    map.put(s, c);
                }
            }
        }
        return map;
    }

    static Map<Integer, MahjongEngine.Claim> robDecisions(MahjongEngine e, MahjongAi bot) {
        Map<Integer, MahjongEngine.Claim> map = new HashMap<>();
        for (int s = 0; s < 4; s++) {
            if (s == e.pendingRobSeat()) {
                continue;
            }
            List<MahjongEngine.Claim> opts = e.robOptions(s);
            if (!opts.isEmpty()) {
                MahjongEngine.Claim c = bot.decideClaim(e, s, opts);
                if (c != null) {
                    map.put(s, c);
                }
            }
        }
        return map;
    }

    /** 136 张闭环：墙 + 四家手牌 + 副露 + 牌河。 */
    static void assertConserved(MahjongEngine e) {
        int total = e.wallRemaining();
        for (int s = 0; s < 4; s++) {
            total += e.hand(s).total();
            for (Meld m : e.melds(s)) {
                total += m.isKong() ? 4 : 3;
            }
            total += e.river(s).size();
        }
        assertEquals(136, total, "张数不闭环");
    }

    /** 活局面 vs 重演局面逐字段相等。 */
    static void assertSameState(MahjongEngine a, MahjongEngine b) {
        assertEquals(a.phase(), b.phase(), "phase");
        assertEquals(a.turnSeat(), b.turnSeat(), "turnSeat");
        assertEquals(a.wallRemaining(), b.wallRemaining(), "wallRemaining");
        assertEquals(a.drawnTile(), b.drawnTile(), "drawnTile");
        assertEquals(a.drawnIsSupplement(), b.drawnIsSupplement(), "drawnIsSupplement");
        assertEquals(a.lastDiscardSeat(), b.lastDiscardSeat(), "lastDiscardSeat");
        assertEquals(a.lastDiscardTile(), b.lastDiscardTile(), "lastDiscardTile");
        assertEquals(a.pendingRobSeat(), b.pendingRobSeat(), "pendingRobSeat");
        assertEquals(a.pendingRobTile(), b.pendingRobTile(), "pendingRobTile");
        assertEquals(a.winnerSeat(), b.winnerSeat(), "winnerSeat");
        assertEquals(a.winTotal(), b.winTotal(), "winTotal");
        assertEquals(a.winTsumo(), b.winTsumo(), "winTsumo");
        assertEquals(a.winResult(), b.winResult(), "winResult");
        assertArrayEquals(a.kongPay(), b.kongPay(), "kongPay");
        for (int s = 0; s < 4; s++) {
            assertArrayEquals(a.counts(s), b.counts(s), "hand seat " + s);
            assertEquals(a.melds(s), b.melds(s), "melds seat " + s);
            assertEquals(a.river(s), b.river(s), "river seat " + s);
        }
    }

    // ------------------------------------------------------------------

    @Test
    void tokenRoundTripEveryStep() {
        for (int g = 0; g < 12; g++) {
            MahjongEngine live = new MahjongEngine();
            MahjongEngine mirror = new MahjongEngine();
            MahjongAi bot = bot(g % 3 == 0 ? AiLevel.BEGINNER : AiLevel.ADVANCED);
            int steps = 0;
            while (!live.isOver() && steps++ < 600) {
                int mc = live.moveCount();
                stepOnce(live, bot);
                assertConserved(live);
                // 摸牌不入 token：只在事件步比对；鸣牌/抢杠窗口中途（token 还差
                // 鸣牌那条）下一事件步再比
                if (live.moveCount() > mc
                        && live.phase() != MahjongEngine.Phase.WAIT_CLAIM
                        && live.phase() != MahjongEngine.Phase.ROB_WINDOW) {
                    mirror.restore(live.historyTokens());
                    assertSameState(live, mirror);
                }
            }
            assertTrue(live.isOver(), "第 " + g + " 局 600 步没终局");
        }
    }

    @Test
    void wallGameWithPassivePlayers() {
        MahjongEngine e = new MahjongEngine();
        MahjongAi passive = new MahjongAi() {
            @Override
            public Stone nextMove(GameEngine engine, StoneColor color) {
                throw new UnsupportedOperationException();
            }

            @Override
            public int decideDiscard(MahjongEngine en, int seat) {
                return en.hand(seat).kinds().get(0);
            }

            @Override
            public MahjongEngine.Claim decideClaim(MahjongEngine en, int seat,
                                                   List<MahjongEngine.Claim> options) {
                return null;
            }

            @Override
            public MahjongEngine.OwnOption decideOwn(MahjongEngine en, int seat,
                                                     List<MahjongEngine.OwnOption> options) {
                return null;
            }
        };
        int guard = 0;
        while (!e.isOver() && guard++ < 400) {
            stepOnce(e, passive);
            assertConserved(e);
        }
        assertTrue(e.wallGame(), "该荒牌");
        assertEquals(-1, e.winnerSeat());
        assertEquals("H", e.historyTokens().get(e.historyTokens().size() - 1));

        MahjongEngine mirror = new MahjongEngine();
        mirror.restore(e.historyTokens());
        assertSameState(e, mirror);
    }

    /**
     * 鸣牌优先级：同一副牌局三个剧本直接喂决定 map——
     * 双碰抢碰（物理上凑不齐 2+2+1，属防御分支）取离放炮家近者；
     * 和 + 碰 -> 和牌压过鸣牌；双和 -> 番高者，平番取近。
     */
    @Test
    void claimPriorityLogic() {
        long seed = 20261226L;

        // 剧本一：双碰 -> seat 1（离放炮家 0 近）
        MahjongEngine e = fresh(seed);
        int t = e.hand(0).kinds().get(0);
        e.discard(t);
        e.resolveClaims(Map.of(1, MahjongEngine.Claim.PON, 2, MahjongEngine.Claim.PON));
        assertEquals(1, e.melds(1).size());
        assertEquals(Meld.Kind.PON, e.melds(1).get(0).kind());
        assertEquals(t, e.melds(1).get(0).tile());
        assertTrue(e.melds(2).isEmpty());
        assertEquals(1, e.turnSeat());
        assertEquals(MahjongEngine.Phase.WAIT_DISCARD, e.phase());
        assertEquals(-1, e.lastDiscardTile());

        // 剧本二：碰 + 和 -> 和牌
        e = fresh(seed);
        t = e.hand(0).kinds().get(0);
        e.discard(t);
        e.resolveClaims(Map.of(1, MahjongEngine.Claim.PON, 2, MahjongEngine.Claim.WIN));
        assertEquals(MahjongEngine.Phase.OVER, e.phase());
        assertEquals(2, e.winnerSeat());
        assertEquals(0, e.winDiscarder());
        assertTrue(e.winTsumo() == false);

        // 剧本三：双和 -> 番高者，平番取近
        e = fresh(seed);
        t = e.hand(0).kinds().get(0);
        e.discard(t);
        int f1 = e.winOn(1, t);
        int f2 = e.winOn(2, t);
        int expect = f1 > f2 ? 1 : f2 > f1 ? 2 : 1;   // 平番：1 比 2 近
        e.resolveClaims(Map.of(1, MahjongEngine.Claim.WIN, 2, MahjongEngine.Claim.WIN));
        assertEquals(MahjongEngine.Phase.OVER, e.phase());
        assertEquals(expect, e.winnerSeat());
        assertEquals(t, e.winTile());
    }

    private static MahjongEngine fresh(long seed) {
        MahjongEngine e = new MahjongEngine();
        e.restore(List.of("#" + seed));
        e.beginTurn();
        return e;
    }

    @Test
    void openKongPaysAndSupplements() {
        for (long seed = 1; seed <= 400; seed++) {
            MahjongEngine e = new MahjongEngine();
            e.restore(List.of("#" + seed));
            e.beginTurn();
            int wallBefore = e.wallRemaining();
            for (int t : e.hand(0).kinds()) {
                int kongSeat = -1;
                for (int s = 1; s < 4; s++) {
                    if (e.hand(s).count(t) == 3) {
                        kongSeat = s;
                        break;
                    }
                }
                if (kongSeat < 0) {
                    continue;
                }
                int riverBefore = e.river(0).size();
                e.discard(t);
                e.resolveClaims(Map.of(kongSeat, MahjongEngine.Claim.KONG_OPEN));
                assertEquals(Meld.Kind.KONG_OPEN, e.melds(kongSeat).get(0).kind());
                assertEquals(riverBefore, e.river(0).size(), "牌河 +1 后鸣杠收回");
                int[] pay = e.kongPay();
                assertEquals(3, pay[kongSeat]);
                for (int s = 0; s < 4; s++) {
                    if (s != kongSeat) {
                        assertEquals(-1, pay[s]);
                    }
                }
                assertEquals(wallBefore - 1, e.wallRemaining(), "杠后补牌摸墙尾");
                assertTrue(e.drawnIsSupplement());
                assertEquals(kongSeat, e.turnSeat());
                assertEquals(MahjongEngine.Phase.WAIT_DISCARD, e.phase());
                return;
            }
        }
        fail("400 个种子没找到明杠局面");
    }

    @Test
    void claimOptionsRespectFanGate() {
        // 剧本扫描：WIN 选项必然 >= 8 番；杠/碰选项必然对应 3/2 张
        boolean sawWin = false;
        outer:
        for (long seed = 1; seed <= 300; seed++) {
            MahjongEngine e = new MahjongEngine();
            e.restore(List.of("#" + seed));
            e.beginTurn();
            for (int t : e.hand(0).kinds()) {
                e.discard(t);
                for (int s = 1; s < 4; s++) {
                    for (MahjongEngine.Claim c : e.claimOptions(s)) {
                        switch (c) {
                            case WIN -> {
                                assertTrue(e.winOn(s, t) >= MahjongEngine.FAN_GATE,
                                        "WIN 选项没过 8 番门: seed " + seed);
                                sawWin = true;
                            }
                            case KONG_OPEN -> assertEquals(3, e.hand(s).count(t));
                            case PON -> assertEquals(2, e.hand(s).count(t));
                        }
                    }
                }
                if (sawWin) {
                    break outer;
                }
                e.restore(List.of("#" + seed));   // 换下一张候选，回到发牌后
                e.beginTurn();
            }
        }
    }
}