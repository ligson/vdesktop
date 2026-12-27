package org.ligson.chess.mahjong;

import org.ligson.chess.core.GameEngine;
import org.ligson.chess.mahjong.fan.FanScorer;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 麻将引擎：墙 / 四家手牌 / 副露 / 牌河 + 事件流（history 是唯一事实）。
 *
 * 阶段机：WAIT_DRAW --beginTurn 摸牌--> WAIT_DISCARD --discard--> WAIT_CLAIM
 *         --resolveClaims（和>杠>碰，全过=下家）--> ...；
 *         加杠另开 ROB_WINDOW（抢杠检查）--> finishAddedKong（补牌或无补牌交下家）。
 *
 * 摸牌/补牌不入 token（墙指针重演复算）；x 事件重演靠前瞻：下一条 token 是
 * p/k/r 就是有人鸣，否则无人鸣 → 交下家 WAIT_DRAW。
 *
 * GameEngine 名义方法：size 34 / stoneAt null / currentTurn 座0=黑。
 */
public class MahjongEngine implements GameEngine {

    public enum Phase { WAIT_DRAW, WAIT_DISCARD, WAIT_CLAIM, ROB_WINDOW, OVER }

    /** 鸣牌选项（对着别人打出的牌）。 */
    public enum Claim { WIN, KONG_OPEN, PON }

    /** 自己回合的动作。 */
    public enum Move { TSUMO, KONG_CLOSED, KONG_ADDED }

    public record OwnOption(Move kind, int tile) {
    }

    /** 历史事件（token 的结构形）。 */
    public record Event(int seat, Kind kind, int tile) {
        public enum Kind { DISCARD, TSUMO, RON, ROB_KONG, PON, KONG_OPEN, KONG_CLOSED, KONG_ADDED, WALL_GAME }

        String token() {
            String seat = String.valueOf(this.seat);
            String t = tile < 0 ? "" : ":" + Tile.of(tile).token();
            return switch (kind) {
                case DISCARD -> "x" + Tile.of(tile).token();
                case TSUMO -> "d" + Tile.of(tile).token();
                case RON -> "r" + seat + t;
                case ROB_KONG -> "R" + seat + t;
                case PON -> "p" + seat;
                case KONG_OPEN -> "k" + seat + t;
                case KONG_CLOSED -> "K" + seat + t;
                case KONG_ADDED -> "a" + seat + t;
                case WALL_GAME -> "H";
            };
        }
    }

    public static final int SEATS = 4;
    private static final int WALL_SIZE = 136;
    private static final int DEAL = 13;
    public static final int FAN_GATE = 8;
    private final int fanGate;
    private final MahjongRuleSet ruleSet;

    // ------------------------------------------------------------------
    // 状态
    // ------------------------------------------------------------------

    private long seed;
    private final int[] wall = new int[WALL_SIZE];
    private int wallTop = 0;
    private int wallTail = WALL_SIZE;

    private final Hand[] hands = new Hand[4];
    private final List<Meld>[] melds = new List[4];
    private final List<Integer>[] rivers = new List[4];

    private Phase phase = Phase.WAIT_DRAW;
    private int turnSeat;
    private int drawnTile = -1;
    private boolean drawnIsSupplement;
    /** 最近一次正常摸牌的旗标（妙手回春/海底，settle 时读）。 */
    private boolean firstDrawFlag;
    private boolean seaBottomFlag;

    private int lastDiscardSeat = -1;
    private int lastDiscardTile = -1;

    /** 加杠待抢杠窗口：杠家 + 被杠的张。 */
    private int pendingRobSeat = -1;
    private int pendingRobTile = -1;

    private final List<Event> events = new ArrayList<>();

    // 终局
    private int winnerSeat = -1;
    private int winTile = -1;
    private int winTotal;
    private boolean winTsumo;
    private int winDiscarder = -1;
    private WinResult winResult = WinResult.empty();
    private final int[] kongPay = new int[4];

    @SuppressWarnings("unchecked")
    public MahjongEngine() {
        this(MahjongRuleSet.FAN_8);
    }

    public MahjongEngine(int fanGate) {
        this(ruleForGate(fanGate));
    }

    public MahjongEngine(MahjongRuleSet ruleSet) {
        if (ruleSet == null) throw new IllegalArgumentException("玩法不能为空");
        this.ruleSet = ruleSet;
        int fanGate = ruleSet.fanGate();
        if (fanGate != 0 && fanGate != 3 && fanGate != 5 && fanGate != 8) {
            throw new IllegalArgumentException("起和番数必须是 0、3、5 或 8");
        }
        this.fanGate = fanGate;
        for (int s = 0; s < 4; s++) {
            hands[s] = new Hand();
            melds[s] = new ArrayList<>();
            rivers[s] = new ArrayList<>();
        }
        seed = new Random().nextLong() & 0x7fff_ffff_ffff_ffffL;
        deal();
    }

    private static MahjongRuleSet ruleForGate(int fanGate) {
        for (MahjongRuleSet rule : MahjongRuleSet.values()) {
            if (rule.fanGate() == fanGate) return rule;
        }
        throw new IllegalArgumentException("起和番数必须是 0、3、5 或 8");
    }

    public int fanGate() {
        return fanGate;
    }

    public MahjongRuleSet ruleSet() { return ruleSet; }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public Phase phase() {
        return phase;
    }

    public int turnSeat() {
        return turnSeat;
    }

    public int[] counts(int seat) {
        return hands[seat].counts();
    }

    public Hand hand(int seat) {
        return hands[seat];
    }

    public List<Meld> melds(int seat) {
        return melds[seat];
    }

    public List<Integer> river(int seat) {
        return rivers[seat];
    }

    public int wallRemaining() {
        return wallTail - wallTop;
    }

    public int drawnTile() {
        return drawnTile;
    }

    public boolean drawnIsSupplement() {
        return drawnIsSupplement;
    }

    public int lastDiscardSeat() {
        return lastDiscardSeat;
    }

    public int lastDiscardTile() {
        return lastDiscardTile;
    }

    public int pendingRobSeat() {
        return pendingRobSeat;
    }

    public int pendingRobTile() {
        return pendingRobTile;
    }

    public long seed() {
        return seed;
    }

    public int winnerSeat() {
        return winnerSeat;
    }

    public int winTile() {
        return winTile;
    }

    public boolean winTsumo() {
        return winTsumo;
    }

    public int winDiscarder() {
        return winDiscarder;
    }

    public int winTotal() {
        return winTotal;
    }

    public WinResult winResult() {
        return winResult;
    }

    public int[] kongPay() {
        return kongPay.clone();
    }

    /** 荒牌？ */
    public boolean wallGame() {
        return phase == Phase.OVER && winnerSeat < 0;
    }

    public static int seatWind(int seat) {
        return Tile.WIND_E + seat;
    }

    // ------------------------------------------------------------------
    // 选项（8 番门槛在三入口共用 FanScorer）
    // ------------------------------------------------------------------

    /** 自摸和的番数（0 = 不能和/不够番）。hand 已含摸张。 */
    public int tsumoFans(int seat) {
        if (phase != Phase.WAIT_DISCARD || drawnTile < 0) {
            return 0;
        }
        WinContext ctx = new WinContext(hands[seat].counts(), melds[seat], drawnTile,
                true, false, drawnIsSupplement, firstDrawFlag, seaBottomFlag,
                seatWind(seat), Tile.WIND_E);
        return FanScorer.score(ctx).total();
    }

    /** 牌型是否已经组成和牌结构，不考虑国标 8 番门槛。 */
    public boolean tsumoShape(int seat) {
        if (phase != Phase.WAIT_DISCARD || drawnTile < 0) {
            return false;
        }
        WinContext ctx = new WinContext(hands[seat].counts(), melds[seat], drawnTile,
                true, false, drawnIsSupplement, firstDrawFlag, seaBottomFlag,
                seatWind(seat), Tile.WIND_E);
        return FanScorer.hasWinningShape(ctx);
    }

    /** 点和番数（0 = 不能和/不够番）。 */
    public int winOn(int seat, int tile) {
        return winOn(seat, tile, false);
    }

    public int winOn(int seat, int tile, boolean robbedKong) {
        int[] c = hands[seat].counts().clone();
        c[tile]++;
        WinContext ctx = new WinContext(c, melds[seat], tile, false, robbedKong,
                false, false, false, seatWind(seat), Tile.WIND_E);
        return FanScorer.score(ctx).total();
    }

    /** 点和牌型是否成立，不考虑国标 8 番门槛。 */
    public boolean winShapeOn(int seat, int tile) {
        int[] c = hands[seat].counts().clone();
        c[tile]++;
        WinContext ctx = new WinContext(c, melds[seat], tile, false, false,
                false, false, false, seatWind(seat), Tile.WIND_E);
        return FanScorer.hasWinningShape(ctx);
    }

    private boolean canWin(int seat, int tile) {
        return winShapeOn(seat, tile) && winOn(seat, tile) >= fanGate;
    }

    /** 鸣牌选项（WAIT_CLAIM，对着 lastDiscardTile）。 */
    public List<Claim> claimOptions(int seat) {
        List<Claim> opts = new ArrayList<>();
        if (phase != Phase.WAIT_CLAIM || lastDiscardTile < 0) {
            return opts;
        }
        int t = lastDiscardTile;
        if (canWin(seat, t)) {
            opts.add(Claim.WIN);
        }
        if (hands[seat].count(t) == 3) {
            opts.add(Claim.KONG_OPEN);
        }
        if (hands[seat].count(t) == 2) {
            opts.add(Claim.PON);
        }
        return opts;
    }

    /** 自己回合选项（WAIT_DISCARD；自摸需刚摸了牌）。 */
    public List<OwnOption> ownOptions(int seat) {
        List<OwnOption> opts = new ArrayList<>();
        if (phase != Phase.WAIT_DISCARD) {
            return opts;
        }
        if (tsumoShape(seat) && tsumoFans(seat) >= fanGate) {
            opts.add(new OwnOption(Move.TSUMO, drawnTile));
        }
        for (int t = 0; t < Tile.KINDS; t++) {
            if (hands[seat].count(t) == 4) {
                opts.add(new OwnOption(Move.KONG_CLOSED, t));
            }
            if (hands[seat].count(t) >= 1) {
                for (Meld m : melds[seat]) {
                    if (m.kind() == Meld.Kind.PON && m.tile() == t) {
                        opts.add(new OwnOption(Move.KONG_ADDED, t));
                        break;
                    }
                }
            }
        }
        return opts;
    }

    /** 抢杠选项（ROB_WINDOW，除杠家外三家）。 */
    public List<Claim> robOptions(int seat) {
        List<Claim> opts = new ArrayList<>();
        if (phase != Phase.ROB_WINDOW || seat == pendingRobSeat) {
            return opts;
        }
        if (winShapeOn(seat, pendingRobTile) && winOn(seat, pendingRobTile, true) >= fanGate) {
            opts.add(Claim.WIN);
        }
        return opts;
    }

    // ------------------------------------------------------------------
    // 动作（实时路径；重演走 replayStep 里的同一批私有件）
    // ------------------------------------------------------------------

    /** 摸牌开回合。墙尽头 -> 记 H、荒牌终局。 */
    public void beginTurn() {
        if (wallTop >= wallTail) {
            events.add(new Event(turnSeat, Event.Kind.WALL_GAME, -1));
            phase = Phase.OVER;
            return;
        }
        drawNormal();
        hands[turnSeat].add(drawnTile);
        phase = Phase.WAIT_DISCARD;
    }

    /** 正常摸一张（墙头），置旗标。 */
    private void drawNormal() {
        int idx = wallTop++;
        drawnTile = wall[idx];
        drawnIsSupplement = false;
        firstDrawFlag = (idx == DEAL * 4);
        seaBottomFlag = (wallTop >= wallTail);
    }

    /** 出牌（seat = turnSeat）。 */
    public void discard(int tile) {
        if (phase != Phase.WAIT_DISCARD) {
            throw new IllegalStateException("WAIT_DISCARD 才能出牌, 当前 " + phase);
        }
        doDiscard(turnSeat, tile);
    }

    private void doDiscard(int seat, int tile) {
        hands[seat].remove(tile);
        rivers[seat].add(tile);
        lastDiscardSeat = seat;
        lastDiscardTile = tile;
        drawnTile = -1;
        drawnIsSupplement = false;
        pendingRobSeat = -1;
        pendingRobTile = -1;
        events.add(new Event(seat, Event.Kind.DISCARD, tile));
        phase = Phase.WAIT_CLAIM;
    }

    /** 自摸和（seat = turnSeat，hand 含摸张）。 */
    public void tsumoWin() {
        int seat = turnSeat;
        events.add(new Event(seat, Event.Kind.TSUMO, drawnTile));
        settle(seat, drawnTile, true, seat, false);
    }

    /** 鸣牌窗口解析：decisions 三家 seat -> Claim（缺席 = 过）。 */
    public void resolveClaims(Map<Integer, Claim> decisions) {
        List<Integer> rons = new ArrayList<>();
        List<Integer> winFans = new ArrayList<>();
        List<Integer> kongs = new ArrayList<>();
        List<Integer> pons = new ArrayList<>();
        for (Map.Entry<Integer, Claim> e : decisions.entrySet()) {
            switch (e.getValue()) {
                case WIN -> {
                    rons.add(e.getKey());
                    winFans.add(winOn(e.getKey(), lastDiscardTile));
                }
                case KONG_OPEN -> kongs.add(e.getKey());
                case PON -> pons.add(e.getKey());
            }
        }
        int discarder = lastDiscardSeat;
        if (!rons.isEmpty()) {   // 一炮一响：番高者，平手取近
            int best = rons.get(0);
            int bestFans = winFans.get(0);
            for (int i = 1; i < rons.size(); i++) {
                int f = winFans.get(i);
                if (f > bestFans || (f == bestFans
                        && dist(rons.get(i), discarder) < dist(best, discarder))) {
                    best = rons.get(i);
                    bestFans = f;
                }
            }
            applyRon(best, lastDiscardTile, discarder);
            return;
        }
        if (!kongs.isEmpty()) {   // 明杠天然唯一（3 张在一家手里）
            applyOpenKong(kongs.get(0), lastDiscardTile, discarder);
            return;
        }
        if (!pons.isEmpty()) {   // 双碰取近放炮家者
            int best = pons.get(0);
            for (int s : pons) {
                if (dist(s, discarder) < dist(best, discarder)) {
                    best = s;
                }
            }
            applyPon(best, lastDiscardTile, discarder);
            return;
        }
        passTurn();
    }

    /** 抢杠窗口解析。 */
    public void resolveRob(Map<Integer, Claim> decisions) {
        int best = -1;
        int bestFans = 0;
        for (Map.Entry<Integer, Claim> e : decisions.entrySet()) {
            if (e.getValue() == Claim.WIN) {
                int f = winOn(e.getKey(), pendingRobTile, true);
                if (f > bestFans
                        || (f == bestFans && best >= 0
                        && dist(e.getKey(), pendingRobSeat) < dist(best, pendingRobSeat))) {
                    best = e.getKey();
                    bestFans = f;
                }
            }
        }
        if (best >= 0) {
            applyRobKong(best, pendingRobTile);
        } else {
            supplement(pendingRobSeat);
        }
    }

    /** 自己回合：暗杠（手中 4 张）。 */
    public void declareClosedKong(int tile) {
        int seat = turnSeat;
        if (phase != Phase.WAIT_DISCARD || hands[seat].count(tile) != 4) {
            throw new IllegalStateException("暗杠不合法: " + Tile.of(tile).token());
        }
        hands[seat].removeAll(tile, tile, tile, tile);
        melds[seat].add(Meld.closedKong(seat, tile));
        payKong(seat, 2);
        events.add(new Event(seat, Event.Kind.KONG_CLOSED, tile));
        drawnTile = -1;
        drawnIsSupplement = false;
        supplement(seat);
    }

    /** 自己回合：加杠（已有碰 + 手中第 4 张）-> ROB_WINDOW。 */
    public void declareAddedKong(int tile) {
        declareAddedKongFor(turnSeat, tile);
    }

    private void declareAddedKongFor(int seat, int tile) {
        if (phase != Phase.WAIT_DISCARD || hands[seat].count(tile) < 1) {
            throw new IllegalStateException("加杠不合法: " + Tile.of(tile).token());
        }
        hands[seat].remove(tile);
        for (int i = 0; i < melds[seat].size(); i++) {
            Meld m = melds[seat].get(i);
            if (m.kind() == Meld.Kind.PON && m.tile() == tile) {
                melds[seat].set(i, Meld.addedKong(seat, tile));
                break;
            }
        }
        payKong(seat, 1);
        events.add(new Event(seat, Event.Kind.KONG_ADDED, tile));
        pendingRobSeat = seat;
        pendingRobTile = tile;
        drawnTile = -1;
        drawnIsSupplement = false;
        phase = Phase.ROB_WINDOW;
    }

    /** 加杠无人抢：补牌（或尾墙尽直接交下家）。 */
    private void finishAddedKong(int seat) {
        supplement(seat);
    }

    // ------------------------------------------------------------------
    // 私有结算件
    // ------------------------------------------------------------------

    private static int dist(int seat, int from) {
        return (seat - from + 4) % 4;
    }

    private void passTurn() {
        turnSeat = (lastDiscardSeat + 1) % 4;
        phase = Phase.WAIT_DRAW;
    }

    /** 杠上补牌（墙尾）。补不成：本轮不摸不打，交下家（§2.4 张数闭环）。 */
    private void supplement(int seat) {
        turnSeat = seat;
        if (wallTop < wallTail) {
            drawnTile = wall[--wallTail];
            drawnIsSupplement = true;
            firstDrawFlag = false;
            seaBottomFlag = false;
            hands[seat].add(drawnTile);
            phase = Phase.WAIT_DISCARD;
        } else {
            drawnTile = -1;
            drawnIsSupplement = false;
            turnSeat = (seat + 1) % 4;
            phase = Phase.WAIT_DRAW;   // 下一家 beginTurn -> H
        }
    }

    private void applyPon(int seat, int tile, int discarder) {
        hands[seat].removeAll(tile, tile);
        melds[seat].add(Meld.pon(seat, tile));
        rivers[discarder].remove(rivers[discarder].size() - 1);
        events.add(new Event(seat, Event.Kind.PON, tile));
        turnSeat = seat;
        drawnTile = -1;
        drawnIsSupplement = false;
        lastDiscardTile = -1;
        phase = Phase.WAIT_DISCARD;
    }

    private void applyOpenKong(int seat, int tile, int discarder) {
        hands[seat].removeAll(tile, tile, tile);
        melds[seat].add(Meld.openKong(seat, tile));
        rivers[discarder].remove(rivers[discarder].size() - 1);
        payKong(seat, 1);
        events.add(new Event(seat, Event.Kind.KONG_OPEN, tile));
        drawnTile = -1;
        drawnIsSupplement = false;
        lastDiscardTile = -1;
        supplement(seat);
    }

    private void applyRon(int seat, int tile, int discarder) {
        rivers[discarder].remove(rivers[discarder].size() - 1);
        hands[seat].add(tile);
        events.add(new Event(seat, Event.Kind.RON, tile));
        settle(seat, tile, false, discarder, false);
    }

    private void applyRobKong(int seat, int tile) {
        hands[seat].add(tile);
        events.add(new Event(seat, Event.Kind.ROB_KONG, tile));
        settle(seat, tile, false, pendingRobSeat, true);
    }

    private void payKong(int seat, int each) {
        kongPay[seat] += 3 * each;
        for (int s = 0; s < 4; s++) {
            if (s != seat) {
                kongPay[s] -= each;
            }
        }
    }

    private void settle(int winner, int tile, boolean tsumo, int discarder, boolean robbed) {
        winTile = tile;
        winTsumo = tsumo;
        winDiscarder = discarder;
        WinContext ctx = new WinContext(hands[winner].counts(), melds[winner], tile,
                tsumo, robbed, tsumo && drawnIsSupplement,
                tsumo && firstDrawFlag, tsumo && seaBottomFlag,
                seatWind(winner), Tile.WIND_E);
        winResult = FanScorer.score(ctx);
        winTotal = winResult.total();
        winnerSeat = winner;
        int[] pay = WinResult.payoffs(winner, winTotal, tsumo, discarder);
        for (int s = 0; s < 4; s++) {
            kongPay[s] += pay[s];
        }
        phase = Phase.OVER;
    }

    // ------------------------------------------------------------------
    // token / 重演 / 悔棋
    // ------------------------------------------------------------------

    @Override
    public List<String> historyTokens() {
        List<String> out = new ArrayList<>();
        out.add("#" + seed + ";rule=" + ruleSet.name());
        for (Event e : events) {
            out.add(e.token());
        }
        return out;
    }

    @Override
    public void restore(List<String> tokens) {
        reset();
        String header = tokens.get(0).substring(1);
        int separator = header.indexOf(';');
        seed = Long.parseLong(separator < 0 ? header : header.substring(0, separator));
        deal();
        for (int i = 1; i < tokens.size(); i++) {
            String next = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
            replayStep(tokens.get(i), next);
        }
    }

    @Override
    public void undoStep() {
        if (events.isEmpty()) {
            return;
        }
        events.remove(events.size() - 1);
        restore(historyTokens());
    }

    private void reset() {
        wallTop = 0;
        wallTail = WALL_SIZE;
        for (int s = 0; s < 4; s++) {
            hands[s] = new Hand();
            melds[s].clear();
            rivers[s].clear();
        }
        phase = Phase.WAIT_DRAW;
        turnSeat = 0;
        drawnTile = -1;
        drawnIsSupplement = false;
        firstDrawFlag = false;
        seaBottomFlag = false;
        lastDiscardSeat = -1;
        lastDiscardTile = -1;
        pendingRobSeat = -1;
        pendingRobTile = -1;
        events.clear();
        winnerSeat = -1;
        winTile = -1;
        winTotal = 0;
        winTsumo = false;
        winDiscarder = -1;
        winResult = WinResult.empty();
        Arrays.fill(kongPay, 0);
    }

    private void deal() {
        List<Integer> tiles = new ArrayList<>(WALL_SIZE);
        for (int i = 0; i < WALL_SIZE; i++) {
            tiles.add(i % Tile.KINDS);        // 34 种 × 4 张
        }
        Collections.shuffle(tiles, new Random(seed));
        for (int i = 0; i < WALL_SIZE; i++) {
            wall[i] = tiles.get(i);
        }
        for (int round = 0; round < DEAL; round++) {
            for (int s = 0; s < 4; s++) {
                hands[s].add(wall[wallTop++]);
            }
        }
    }

    /** 重演一条 event（next = 下一条 token，判鸣牌用前瞻）。 */
    private void replayStep(String tk, String next) {
        switch (tk.charAt(0)) {
            case 'x' -> {
                int seat = turnSeat;
                int tile = Tile.parseId(tk.substring(1));
                if (phase == Phase.WAIT_DRAW) {
                    drawNormal();
                    hands[seat].add(drawnTile);
                }
                doDiscard(seat, tile);
                if (next == null || !isClaimStart(next)) {
                    turnSeat = (seat + 1) % 4;   // 无人鸣
                    phase = Phase.WAIT_DRAW;
                }
            }
            case 'd' -> {
                int tile = Tile.parseId(tk.substring(1));
                if (phase == Phase.WAIT_DRAW) {
                    drawNormal();
                    hands[turnSeat].add(drawnTile);
                }
                events.add(new Event(turnSeat, Event.Kind.TSUMO, tile));
                settle(turnSeat, tile, true, turnSeat, false);
            }
            case 'r' -> {
                String[] p = tk.substring(1).split(":");
                applyRon(Integer.parseInt(p[0]), Tile.parseId(p[1]), lastDiscardSeat);
            }
            case 'R' -> {
                String[] p = tk.substring(1).split(":");
                applyRobKong(Integer.parseInt(p[0]), Tile.parseId(p[1]));
            }
            case 'p' -> applyPon(Integer.parseInt(tk.substring(1)), lastDiscardTile, lastDiscardSeat);
            case 'k' -> {
                String[] p = tk.substring(1).split(":");
                applyOpenKong(Integer.parseInt(p[0]), Tile.parseId(p[1]), lastDiscardSeat);
            }
            case 'K' -> {
                String[] p = tk.substring(1).split(":");
                int seat = Integer.parseInt(p[0]);
                int tile = Tile.parseId(p[1]);
                if (phase == Phase.WAIT_DRAW) {   // 自己回合的杠：摸张还没入账
                    drawNormal();
                    hands[turnSeat].add(drawnTile);
                    phase = Phase.WAIT_DISCARD;
                }
                hands[seat].removeAll(tile, tile, tile, tile);
                melds[seat].add(Meld.closedKong(seat, tile));
                payKong(seat, 2);
                events.add(new Event(seat, Event.Kind.KONG_CLOSED, tile));
                drawnTile = -1;
                drawnIsSupplement = false;
                supplement(seat);
            }
            case 'a' -> {
                String[] p = tk.substring(1).split(":");
                int seat = Integer.parseInt(p[0]);
                int tile = Tile.parseId(p[1]);
                if (phase == Phase.WAIT_DRAW) {   // 同 'K'：杠前摸张补账
                    drawNormal();
                    hands[turnSeat].add(drawnTile);
                    phase = Phase.WAIT_DISCARD;
                }
                declareAddedKongFor(seat, tile);
                if (next == null || !next.startsWith("R")) {
                    finishAddedKong(seat);   // 没人抢：补牌收场
                }
            }
            case 'H' -> {
                events.add(new Event(turnSeat, Event.Kind.WALL_GAME, -1));
                phase = Phase.OVER;
            }
            default -> throw new IllegalArgumentException("未知 token: " + tk);
        }
    }

    /** 紧跟 x 之后算"有人鸣"的 token（抢杠 R 只跟在 a 后）。 */
    private static boolean isClaimStart(String tk) {
        char c = tk.charAt(0);
        return c == 'p' || c == 'k' || c == 'r';
    }

    // ------------------------------------------------------------------
    // GameEngine 名义方法
    // ------------------------------------------------------------------

    @Override
    public int size() {
        return Tile.KINDS;
    }

    @Override
    public boolean inBounds(int row, int col) {
        return false;
    }

    @Override
    public StoneColor stoneAt(int row, int col) {
        return null;
    }

    @Override
    public boolean isEmpty(int row, int col) {
        return false;
    }

    @Override
    public StoneColor currentTurn() {
        return turnSeat == 0 ? StoneColor.BLACK : StoneColor.WHITE;
    }

    @Override
    public int moveCount() {
        return events.size();
    }

    @Override
    public boolean isOver() {
        return phase == Phase.OVER;
    }
}
