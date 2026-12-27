package org.ligson.chess.ui;

import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.mahjong.MahjongAi;
import org.ligson.chess.mahjong.MahjongEngine;
import org.ligson.chess.mahjong.MahjongGame;
import org.ligson.chess.mahjong.MahjongRuleSet;
import org.ligson.chess.mahjong.Meld;
import org.ligson.chess.mahjong.Shanten;
import org.ligson.chess.mahjong.Tile;
import org.ligson.chess.mahjong.WinContext;
import org.ligson.chess.mahjong.WinResult;
import org.ligson.chess.mahjong.fan.FanScorer;
import org.ligson.chess.model.StoneColor;

import javax.swing.Timer;
import javax.swing.JOptionPane;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 麻将牌桌面板：13×17 网格当画布（17 列 × 56 = 996 宽），网格/星位/坐标全
 * 覆写成空操作，paintExtras 里自绘牌桌——四家手牌（AI 背面）、牌河、副露、
 * 中央信息、鸣牌/自己回合动作条。
 *
 * 驱动模型：javax.swing.Timer 450ms 一步（EDT）——WAIT_DRAW 摸、AI 回合
 * decideOwn/discard、WAIT_CLAIM/ROB_WINDOW 收 AI 决定后 resolve；人类选项
 * 出现时动作条挂起等待点击（1/2/3/4 快捷键，P = 过）。人类出牌两段式：
 * 点选 + 再点同张打出。
 *
 * 结算：终局卡加高到 380（按钮区之下画番种明细 + 四家收支，杠钱已并入）。
 */
public class MahjongPanel extends GameHostPanel {

    private static final String[] SEAT_NAMES = {"东", "南", "西", "北"};
    private static final int TICK_MS = 450;

    /** 牌桌布局（棋盘设计坐标，boardW 996 × boardH 962）。 */
    private static final int TW = 44, TH = 62;          // 人类手牌
    private static final int HAND_Y = 806, HAND_X = 36;
    private static final int MTW = 26, MTH = 36;        // 副露（横排）
    private static final int RTW = 30, RTH = 42;        // 牌河
    private static final int BAR_Y = 736, BAR_H = 44;
    private static final int[][] RIVER_ANCHOR = {       // 按座位
            {403, 556}, {654, 352}, {403, 118}, {152, 352}};

    /** 动作条一项：名字 + 是否"过"（P 键）+ 点击执行。 */
    private record BarEntry(String name, boolean pass, Runnable act) {
    }

    private final Timer timer = new Timer(TICK_MS, ev -> step());

    private final List<Rectangle> handRects = new ArrayList<>();
    private final List<Integer> handKinds = new ArrayList<>();
    private final List<Rectangle> barRects = new ArrayList<>();
    private List<BarEntry> barEntries = List.of();
    private String barKey = "";
    private String infoKey = "";
    private String infoText;

    private int selectedTile = -1;
    private boolean aiDrew;
    private boolean recorded;
    private int barHot = -1;
    /** Default local rules: 无吃无番推倒胡, shape alone is enough to win. */
    private MahjongRuleSet ruleSet = MahjongRuleSet.LOCAL_PUSH_OVER;
    private boolean autoPlay;
    private int declinedWinTile = -1;
    private boolean listenPrompt;

    public MahjongPanel(App app, SessionStore store, Profile profile) {
        super(new MahjongGame(), profile, store, app);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int i = switch (e.getKeyCode()) {
                    case KeyEvent.VK_1, KeyEvent.VK_NUMPAD1 -> 0;
                    case KeyEvent.VK_2, KeyEvent.VK_NUMPAD2 -> 1;
                    case KeyEvent.VK_3, KeyEvent.VK_NUMPAD3 -> 2;
                    case KeyEvent.VK_4, KeyEvent.VK_NUMPAD4 -> 3;
                    default -> -1;
                };
                if (i >= 0 && i < barEntries.size()) {
                    barEntries.get(i).act().run();
                    requestFocusInWindow();
                }
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int[] p = toBoard(e.getX(), e.getY());
                int h = -1;
                for (int i = 0; i < barRects.size(); i++) {
                    if (barRects.get(i).contains(p[0], p[1])) {
                        h = i;
                    }
                }
                if (h != barHot) {
                    barHot = h;
                    repaint();
                }
            }
        });
        timer.start();
    }

    private MahjongEngine mj() {
        return (MahjongEngine) engine();
    }

    private MahjongAi bot() {
        return (MahjongAi) ai;
    }

    @Override
    protected org.ligson.chess.core.GameEngine createEngine() {
        return new MahjongEngine(ruleSet);
    }

    @Override
    protected void setPlaySpeed(double speed) {
        timer.setDelay(Math.max(120, (int) Math.round(TICK_MS / speed)));
        SoundManager.setPlaybackSpeed(speed);
    }

    @Override
    protected boolean onChooserClick(int x, int y) {
        if (y >= 660 && y <= 705 && x >= 410 && x <= 586) {
            JOptionPane.showMessageDialog(this,
                    ruleSet.label() + "\n\n" + ruleSet.description()
                            + "\n庄家胡牌连庄，庄家输牌轮下一家。流局无人赔钱。",
                    "玩法说明 · " + ruleSet.label(), JOptionPane.INFORMATION_MESSAGE);
            return true;
        }
        if (y < 600 || y > 650) {
            return false;
        }
        MahjongRuleSet[] rules = MahjongRuleSet.values();
        for (int i = 0; i < rules.length; i++) {
            int left = 168 + i * 132;
            if (x >= left && x <= left + 112) {
                ruleSet = rules[i];
                repaint();
                return true;
            }
        }
        return false;
    }

    @Override
    protected void drawChooserExtras(Graphics2D g2) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 15));
        g2.setColor(new Color(255, 235, 195));
        drawCentered(g2, "选择玩法", boardW() / 2, 592);
        MahjongRuleSet[] rules = MahjongRuleSet.values();
        for (int i = 0; i < rules.length; i++) {
            int x = 168 + i * 132;
            boolean selected = ruleSet == rules[i];
            g2.setColor(selected ? new Color(145, 100, 42, 245) : new Color(45, 75, 58, 235));
            g2.fillRoundRect(x, 604, 112, 42, 12, 12);
            g2.setColor(selected ? new Color(255, 220, 140) : new Color(190, 220, 202));
            g2.drawRoundRect(x, 604, 112, 42, 12, 12);
            g2.setColor(Color.WHITE);
            drawCentered(g2, rules[i].label(), x + 56, 630);
        }
        g2.setColor(new Color(45, 75, 58, 235));
        g2.fillRoundRect(410, 660, 176, 42, 12, 12);
        g2.setColor(new Color(190, 220, 202));
        g2.drawRoundRect(410, 660, 176, 42, 12, 12);
        g2.setColor(Color.WHITE);
        drawCentered(g2, "查看玩法说明", 498, 686);
    }

    @Override
    protected String chooserTitle() {
        return "选择难度与玩法";
    }

    private static String seatName(int s) {
        return s == 0 ? "你" : SEAT_NAMES[s] + "家";
    }

    // ------------------------------------------------------------------
    // 画布覆写：网格全空操作，牌桌自绘
    // ------------------------------------------------------------------

    @Override
    protected int cellSize() {
        return 56;
    }

    @Override
    protected int bottomMargin() {
        return 240;
    }

    @Override
    protected void drawGrid(Graphics2D g2) {
    }

    @Override
    protected void drawStars(Graphics2D g2) {
    }

    @Override
    protected void drawCoords(Graphics2D g2) {
    }

    @Override
    protected void drawStones(Graphics2D g2, org.ligson.chess.core.GameEngine engine) {
    }

    @Override
    protected Rectangle cardRect() {
        return new Rectangle((boardW() - CARD_W) / 2, (boardH() - 380) / 2, CARD_W, 380);
    }

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (gameOver) {                       // 结算明细画在基座卡片之上（番种 + 收支）
            Graphics2D g2 = boardGraphics(g);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            drawSettlement(g2);
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------
    // 流程钩子
    // ------------------------------------------------------------------

    @Override
    void resume(SavedSession session) {
        if (session != null && session.tokens() != null && !session.tokens().isEmpty()) {
            String header = session.tokens().get(0);
            int marker = header.indexOf(";rule=");
            if (marker >= 0) ruleSet = MahjongRuleSet.fromId(header.substring(marker + 6));
        }
        super.resume(session);
        recorded = mj().isOver();             // 恢复的就是终局存档时别再记一遍战绩
    }

    @Override
    protected void onGameReset() {
        selectedTile = -1;
        aiDrew = false;
        autoPlay = false;
        declinedWinTile = -1;
        listenPrompt = false;
        barHot = -1;
        barKey = "";
        infoKey = "";
        infoText = null;
        handRects.clear();
        handKinds.clear();
        barRects.clear();
        barEntries = List.of();
    }

    @Override
    protected boolean supportsPass() {
        MahjongEngine e = mj();
        return (e.phase() == MahjongEngine.Phase.WAIT_CLAIM && !humanClaimOptions(e).isEmpty())
                || (e.phase() == MahjongEngine.Phase.ROB_WINDOW && !e.robOptions(0).isEmpty());
    }

    @Override
    protected void doPass() {
        MahjongEngine e = mj();
        if (e.phase() == MahjongEngine.Phase.WAIT_CLAIM) {
            resolveClaimsWindow(e, null);
        } else if (e.phase() == MahjongEngine.Phase.ROB_WINDOW) {
            resolveRobWindow(e, null);
        }
    }

    /** 悔棋：弹事件直到"轮到你摸牌"（ draws 不入 token，同种子重演复摸）。 */
    @Override
    protected void undo() {
        MahjongEngine e = mj();
        if (phase() != Phase.PLAYING || e.moveCount() == 0) {
            return;
        }
        do {
            e.undoStep();
        } while (e.moveCount() > 0
                && !(e.turnSeat() == 0 && e.phase() == MahjongEngine.Phase.WAIT_DRAW));
        gameOver = false;
        recorded = false;
        notice = null;
        onGameReset();
        repaint();
        requestFocusInWindow();
    }

    // ------------------------------------------------------------------
    // 驱动：450ms 一步
    // ------------------------------------------------------------------

    private void step() {
        if (phase() != Phase.PLAYING) {
            return;
        }
        MahjongEngine e = mj();
        switch (e.phase()) {
            case WAIT_DRAW -> {
                e.beginTurn();
                // 摸牌只播放轻提示音，牌名播报只在真正打出牌时播放，避免两段人声重叠。
                SoundManager.play("mahjong", SoundManager.Effect.DRAW);
                if (e.isOver()) {
                    finishGameOver();
                    return;
                }
                if (e.turnSeat() != 0) {
                    aiDrew = true;            // 下一拍 AI 出动作
                }
            }
            case WAIT_DISCARD -> {
                if (e.turnSeat() == 0) {
                    if (autoPlay) {
                        List<MahjongEngine.OwnOption> options = e.ownOptions(0);
                        boolean winPrompt = options.stream().anyMatch(o ->
                                o.kind() == MahjongEngine.Move.TSUMO && o.tile() != declinedWinTile);
                        boolean kongPrompt = options.stream().anyMatch(o ->
                                o.kind() != MahjongEngine.Move.TSUMO);
                        if (!winPrompt && !kongPrompt) {
                            autoDiscardHuman(e);
                        }
                    }
                    return;                   // 等人类点牌
                }
                if (aiDrew) {
                    aiDrew = false;
                    aiOwn(e, e.turnSeat());
                } else {
                    int tile = bot().decideDiscard(e, e.turnSeat());
                    e.discard(tile);
                    SoundManager.playMahjongTile(tile, true);
                }
            }
            case WAIT_CLAIM -> {
                boolean humanShape = e.lastDiscardSeat() != 0
                        && e.winShapeOn(0, e.lastDiscardTile());
                if (humanClaimOptions(e).isEmpty() && !humanShape && !listenPrompt) {
                    resolveClaimsWindow(e, null);
                }                             // 有你的选项 -> 动作条挂起等点击
            }
            case ROB_WINDOW -> {
                if (e.robOptions(0).isEmpty()) {
                    resolveRobWindow(e, null);
                }
            }
            case OVER -> finishGameOver();
        }
        repaint();
    }

    private void aiOwn(MahjongEngine e, int seat) {
        List<MahjongEngine.OwnOption> opts = e.ownOptions(seat);
        MahjongEngine.OwnOption o = bot().decideOwn(e, seat, opts);
        if (o == null) {
            int tile = bot().decideDiscard(e, seat);
            e.discard(tile);
            SoundManager.playMahjongTile(tile, true);
        } else {
            switch (o.kind()) {
                case TSUMO -> {
                    e.tsumoWin();
                    SoundManager.play("mahjong", SoundManager.Effect.HU);
                }
                case KONG_CLOSED -> {
                    e.declareClosedKong(o.tile());
                    SoundManager.play("mahjong", SoundManager.Effect.KONG);
                }
                case KONG_ADDED -> {
                    e.declareAddedKong(o.tile());
                    SoundManager.play("mahjong", SoundManager.Effect.KONG);
                }
            }
        }
    }

    private void autoDiscardHuman(MahjongEngine e) {
        int tile = bot().decideDiscard(e, 0);
        e.discard(tile);
        SoundManager.speakMahjongTile(tile);
        declinedWinTile = -1;
        repaint();
    }

    /** 人类打出的一张（两段式点选）。 */
    @Override
    protected void onPlayClick(int x, int y) {
        for (int i = 0; i < barRects.size(); i++) {
            if (barRects.get(i).contains(x, y)) {
                barEntries.get(i).act().run();
                return;
            }
        }
        MahjongEngine e = mj();
        if (e.phase() != MahjongEngine.Phase.WAIT_DISCARD || e.turnSeat() != 0) {
            return;
        }
        for (int i = 0; i < handRects.size(); i++) {
            if (handRects.get(i).contains(x, y)) {
                int kind = handKinds.get(i);
                if (selectedTile == kind) {
                    e.discard(kind);
                    SoundManager.speakMahjongTile(kind);
                    selectedTile = -1;
                    declinedWinTile = -1;
                    listenPrompt = isHumanTenpaiAfterDiscard(e);
                    infoKey = "";
                } else {
                    selectedTile = kind;
                }
                repaint();
                return;
            }
        }
    }

    /** 鸣牌窗口的解析：AI 决定 + 人类决定（null = 过）一起交给引擎排序。 */
    private void resolveClaimsWindow(MahjongEngine e, MahjongEngine.Claim human) {
        Map<Integer, MahjongEngine.Claim> map = new HashMap<>();
        int discarder = e.lastDiscardSeat();
        for (int s = 0; s < 4; s++) {
            if (s == discarder || s == 0) {
                continue;
            }
            List<MahjongEngine.Claim> opts = e.claimOptions(s);
            if (!opts.isEmpty()) {
                MahjongEngine.Claim c = bot().decideClaim(e, s, opts);
                if (c != null) {
                    map.put(s, c);
                }
            }
        }
        if (human != null) {
            map.put(0, human);
        }
        e.resolveClaims(map);
        if (listenPrompt && human == null && e.lastDiscardSeat() == 0) {
            listenPrompt = false;
        }
        repaint();
    }

    private void resolveRobWindow(MahjongEngine e, MahjongEngine.Claim human) {
        Map<Integer, MahjongEngine.Claim> map = new HashMap<>();
        for (int s = 0; s < 4; s++) {
            if (s == e.pendingRobSeat() || s == 0) {
                continue;
            }
            List<MahjongEngine.Claim> opts = e.robOptions(s);
            if (!opts.isEmpty()) {
                MahjongEngine.Claim c = bot().decideClaim(e, s, opts);
                if (c != null) {
                    map.put(s, c);
                }
            }
        }
        if (human != null) {
            map.put(0, human);
        }
        e.resolveRob(map);
        repaint();
    }

    /** 人类的鸣牌选项（自己刚打的牌不算）。 */
    private List<MahjongEngine.Claim> humanClaimOptions(MahjongEngine e) {
        return e.lastDiscardSeat() == 0 ? List.of() : e.claimOptions(0);
    }

    private void finishGameOver() {
        gameOver = true;
        if (!recorded) {
            recorded = true;
            MahjongEngine e = mj();
            recordResult(e.winnerSeat() == 0 ? HUMAN
                    : e.winnerSeat() < 0 ? null : AI_COLOR);
        }
        repaint();
    }

    // ------------------------------------------------------------------
    // 牌桌绘制
    // ------------------------------------------------------------------

    @Override
    protected void paintExtras(Graphics2D g2) {
        MahjongEngine e = mj();
        drawFelt(g2);
        drawSeatLabels(g2, e);
        for (int s = 1; s < 4; s++) {
            drawRiver(g2, e, s);
            drawAiMelds(g2, e, s);
        }
        drawAiHands(g2, e);
        drawRiver(g2, e, 0);          // 自家牌河（上面的循环从 1 号位起）
        drawHumanMelds(g2, e);
        drawHumanHand(g2, e);
        drawCenter(g2, e);
        drawBar(g2, e);
    }

    private void drawFelt(Graphics2D g2) {
        g2.setPaint(new GradientPaint(140, 78, new Color(0x36, 0x7C, 0x58),
                856, 778, new Color(0x1C, 0x4D, 0x39)));
        g2.fillRoundRect(140, 78, 716, 700, 28, 28);
        g2.setColor(new Color(0x13, 0x3C, 0x2D));
        g2.setStroke(new java.awt.BasicStroke(3f));
        g2.drawRoundRect(140, 78, 716, 700, 28, 28);
        g2.setColor(new Color(255, 255, 255, 34));
        g2.drawRoundRect(148, 86, 700, 684, 24, 24);
        g2.setColor(new Color(255, 255, 255, 14));
        g2.fillRoundRect(164, 102, 668, 652, 20, 20);
    }

    private void drawSeatLabels(Graphics2D g2, MahjongEngine e) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 14));
        int[][] pos = {{470, 748}, {776, 334}, {470, 104}, {190, 334}};
        for (int s = 0; s < 4; s++) {
            boolean turn = e.turnSeat() == s && e.phase() != MahjongEngine.Phase.OVER
                    && phase() == Phase.PLAYING;
            String label = s == 0 ? "东家 · 你" : SEAT_NAMES[s] + "家";
            int width = g2.getFontMetrics().stringWidth(label) + 24;
            int x = pos[s][0] - width / 2;
            int y = pos[s][1] - 20;
            g2.setColor(turn ? new Color(116, 82, 32, 235) : new Color(12, 54, 39, 220));
            g2.fillRoundRect(x, y, width, 28, 14, 14);
            g2.setColor(turn ? new Color(255, 220, 140) : new Color(190, 220, 202));
            g2.drawRoundRect(x, y, width, 28, 14, 14);
            g2.drawString(label, pos[s][0] - g2.getFontMetrics().stringWidth(label) / 2, y + 19);
        }
    }

    private void drawAiHands(Graphics2D g2, MahjongEngine e) {
        boolean reveal = e.isOver();          // 终局四家亮牌（结算卡上写着呢）
        for (int s = 1; s < 4; s++) {
            java.util.List<Integer> tiles = e.hand(s).tiles();
            int n = tiles.size();
            if (s == 2) {                     // 对家：顶边横排
                int x = (boardW() - n * 26) / 2;
                for (int i = 0; i < n; i++) {
                    TileSprite.draw(g2, x + i * 26, 12, 24, 32,
                            reveal ? Tile.of(tiles.get(i)) : null, false);
                }
            } else {                          // 左北 / 右南：竖排
                int y = (boardH() - n * 34) / 2;
                int x = s == 3 ? 16 : boardW() - 40;
                for (int i = 0; i < n; i++) {
                    TileSprite.draw(g2, x, y + i * 34, 24, 32,
                            reveal ? Tile.of(tiles.get(i)) : null, false);
                }
            }
        }
    }

    private void drawRiver(Graphics2D g2, MahjongEngine e, int seat) {
        int[] a = RIVER_ANCHOR[seat];
        List<Integer> river = e.river(seat);
        for (int i = 0; i < river.size(); i++) {
            double x = a[0] + (i % 6) * (RTW + 2);
            double y = a[1] + (i / 6) * (RTH + 2);
            boolean hot = seat == e.lastDiscardSeat() && i == river.size() - 1
                    && e.phase() == MahjongEngine.Phase.WAIT_CLAIM;
            TileSprite.draw(g2, x, y, RTW, RTH, Tile.of(river.get(i)), false);
            if (hot) {
                g2.setColor(new Color(220, 60, 50));
                g2.setStroke(new java.awt.BasicStroke(2f));
                g2.drawRoundRect((int) x, (int) y, RTW, RTH, 6, 6);
            }
        }
    }

    private static int meldTiles(Meld m) {
        return m.isKong() ? 4 : 3;
    }

    private static int meldW(Meld m) {
        return meldTiles(m) * (MTW + 2) - 2;
    }

    private void drawMeldRowH(Graphics2D g2, int x, int y, Meld m) {
        int n = meldTiles(m);
        for (int i = 0; i < n; i++) {
            Tile t = (m.kind() == Meld.Kind.KONG_CLOSED && (i == 0 || i == 3))
                    ? null : Tile.of(m.tile());
            TileSprite.draw(g2, x + i * (MTW + 2), y, MTW, MTH, t, false);
        }
    }

    private void drawMeldRowV(Graphics2D g2, int x, int y, Meld m) {
        int n = meldTiles(m);
        for (int i = 0; i < n; i++) {
            Tile t = (m.kind() == Meld.Kind.KONG_CLOSED && (i == 0 || i == 3))
                    ? null : Tile.of(m.tile());
            TileSprite.draw(g2, x, y + i * (MTW + 2), MTW, MTH, t, false);
        }
    }

    private void drawAiMelds(Graphics2D g2, MahjongEngine e, int seat) {
        List<Meld> melds = e.melds(seat);
        if (melds.isEmpty()) {
            return;
        }
        if (seat == 2) {                      // 对家：顶边右对齐横排
            int total = 0;
            for (Meld m : melds) {
                total += meldW(m) + 12;
            }
            int x = boardW() - 20 - total + 12;
            int y = 54;
            for (Meld m : melds) {
                drawMeldRowH(g2, x, y, m);
                x += meldW(m) + 12;
            }
        } else {                              // 左/右：竖排堆叠
            int y = 130;
            int x = seat == 3 ? 54 : boardW() - 54 - MTW;
            for (Meld m : melds) {
                drawMeldRowV(g2, x, y, m);
                y += meldTiles(m) * (MTW + 2) - 2 + 12;
            }
        }
    }

    private void drawHumanMelds(Graphics2D g2, MahjongEngine e) {
        List<Meld> melds = e.melds(0);
        if (melds.isEmpty()) {
            return;
        }
        int x = HAND_X + handWidth(e) + 24;
        int y = HAND_Y + (TH - MTH) / 2;
        for (Meld m : melds) {
            drawMeldRowH(g2, x, y, m);
            x += meldW(m) + 12;
        }
    }

    private int handWidth(MahjongEngine e) {
        return e.hand(0).total() * (TW + 2) - 2 + (e.drawnTile() >= 0 ? 20 : 0);
    }

    private void drawHumanHand(Graphics2D g2, MahjongEngine e) {
        handRects.clear();
        handKinds.clear();
        double x = HAND_X;
        boolean drawnShown = false;
        for (int kind : e.hand(0).kinds()) {
            int n = e.counts(0)[kind];
            for (int c = 0; c < n; c++) {
                boolean isDrawn = e.drawnTile() >= 0 && kind == e.drawnTile()
                        && !drawnShown && c == n - 1;
                if (isDrawn) {
                    drawnShown = true;
                    x += 20;
                }
                boolean sel = selectedTile == kind;
                double ty = sel ? HAND_Y - 10 : HAND_Y;
                TileSprite.draw(g2, x, ty, TW, TH, Tile.of(kind), sel);
                handRects.add(new Rectangle((int) x, (int) ty, TW, TH));
                handKinds.add(kind);
                x += TW + 2;
            }
        }
    }

    private void drawCenter(Graphics2D g2, MahjongEngine e) {
        Rectangle box = new Rectangle(418, 336, 160, 108);
        g2.setColor(new Color(0, 0, 0, 120));
        g2.fillRoundRect(box.x, box.y, box.width, box.height, 14, 14);
        g2.setColor(new Color(200, 180, 140, 160));
        g2.setStroke(new java.awt.BasicStroke(1.2f));
        g2.drawRoundRect(box.x, box.y, box.width, box.height, 14, 14);

        int cx = box.x + box.width / 2;
        g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g2.setColor(new Color(210, 200, 180));
        drawCentered(g2, "東 家", cx, box.y + 24);
        g2.setFont(new Font("SansSerif", Font.BOLD, 22));
        g2.setColor(Color.WHITE);
        String wallText = e.wallRemaining() == 0 && !e.isOver()
                ? "余墙 0 · 末张待处理"
                : "余墙 " + e.wallRemaining();
        drawCentered(g2, e.wallGame() ? "荒牌流局" : wallText, cx, box.y + 54);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
        if (e.phase() != MahjongEngine.Phase.OVER && phase() == Phase.PLAYING) {
            g2.setColor(e.turnSeat() == 0 ? new Color(255, 210, 120)
                    : new Color(210, 200, 180));
            drawCentered(g2, seatName(e.turnSeat()) + " 行牌", cx, box.y + 82);
        }
    }

    private static void drawCentered(Graphics2D g2, String s, int cx, int y) {
        int w = g2.getFontMetrics().stringWidth(s);
        g2.drawString(s, cx - w / 2, y);
    }

    // ------------------------------------------------------------------
    // 动作条（鸣牌 / 抢杠 / 自己回合）
    // ------------------------------------------------------------------

    private void drawBar(Graphics2D g2, MahjongEngine e) {
        rebuildBar(e);
        barRects.clear();
        if (barEntries.isEmpty()) {
            return;
        }
        g2.setFont(new Font("SansSerif", Font.BOLD, 15));
        int gap = 12;
        int[] ws = new int[barEntries.size()];
        int total = 0;
        for (int i = 0; i < barEntries.size(); i++) {
            ws[i] = g2.getFontMetrics().stringWidth(barEntries.get(i).name()) + 32;
            total += ws[i] + gap;
        }
        total -= gap;
        int x = (boardW() - total) / 2;
        for (int i = 0; i < barEntries.size(); i++) {
            Rectangle r = new Rectangle(x, BAR_Y, ws[i], BAR_H);
            barRects.add(r);
            boolean hot = i == barHot;
            g2.setColor(hot ? new Color(120, 85, 40, 235) : new Color(55, 40, 22, 225));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setColor(hot ? new Color(255, 210, 120) : new Color(200, 180, 140));
            g2.setStroke(new java.awt.BasicStroke(1.4f));
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setColor(Color.WHITE);
            drawCentered(g2, barEntries.get(i).name(), r.x + r.width / 2, r.y + 28);
            x += ws[i] + gap;
        }
    }

    private void rebuildBar(MahjongEngine e) {
        String key = e.moveCount() + "|" + e.drawnTile() + "|" + e.phase()
                + "|" + e.turnSeat() + "|" + e.lastDiscardSeat();
        if (key.equals(barKey)) {
            return;
        }
        barKey = key;
        List<BarEntry> entries = new ArrayList<>();
        switch (e.phase()) {
            case WAIT_DISCARD -> {
                if (e.turnSeat() == 0) {
                    if (!autoPlay && isHumanTenpai(e)) {
                        entries.add(new BarEntry("听牌自动打", false, () -> {
                            autoPlay = true;
                            notice("已听牌，后续自动出牌");
                            repaint();
                        }));
                    }
                    for (MahjongEngine.OwnOption o : e.ownOptions(0)) {
                        switch (o.kind()) {
                            case TSUMO -> entries.add(new BarEntry(
                                    "自摸 " + e.tsumoFans(0) + " 番", false,
                                    () -> {
                                        mj().tsumoWin();
                                        repaint();
                                    }));
                            case KONG_CLOSED -> entries.add(new BarEntry(
                                    "暗杠 " + Tile.of(o.tile()).token(), false,
                                    () -> {
                                        mj().declareClosedKong(o.tile());
                                        selectedTile = -1;
                                        infoKey = "";
                                        repaint();
                                    }));
                            case KONG_ADDED -> entries.add(new BarEntry(
                                    "加杠 " + Tile.of(o.tile()).token(), false,
                                    () -> {
                                        mj().declareAddedKong(o.tile());
                                        selectedTile = -1;
                                        infoKey = "";
                                        repaint();
                                    }));
                        }
                    }
                }
                    if (e.ownOptions(0).stream().anyMatch(o ->
                            o.kind() == MahjongEngine.Move.TSUMO && o.tile() != declinedWinTile)) {
                        entries.add(new BarEntry("不和", true, () -> {
                            declinedWinTile = e.drawnTile();
                            if (autoPlay) {
                                autoDiscardHuman(mj());
                            } else {
                                repaint();
                            }
                        }));
                    }
            }
            case WAIT_CLAIM -> {
                if (listenPrompt && e.lastDiscardSeat() == 0) {
                    entries.add(new BarEntry("听牌", false, () -> {
                        autoPlay = true;
                        listenPrompt = false;
                        notice("已听牌，后续自动出牌");
                        resolveClaimsWindow(mj(), null);
                    }));
                    entries.add(new BarEntry("暂不听", true, () -> {
                        listenPrompt = false;
                        resolveClaimsWindow(mj(), null);
                    }));
                }
                if (e.lastDiscardSeat() != 0 && e.winShapeOn(0, e.lastDiscardTile())
                        && humanClaimOptions(e).isEmpty()) {
                    entries.add(new BarEntry("牌型成立但番数不足", true, () ->
                            resolveClaimsWindow(mj(), null)));
                }
                for (MahjongEngine.Claim c : humanClaimOptions(e)) {
                    switch (c) {
                        case WIN -> entries.add(new BarEntry(
                                "和 " + e.winOn(0, e.lastDiscardTile()) + " 番", false,
                                () -> {
                                    resolveClaimsWindow(mj(), MahjongEngine.Claim.WIN);
                                    SoundManager.play("mahjong", SoundManager.Effect.HU);
                                }));
                        case KONG_OPEN -> entries.add(new BarEntry("明杠", false,
                                () -> {
                                    resolveClaimsWindow(mj(), MahjongEngine.Claim.KONG_OPEN);
                                    SoundManager.play("mahjong", SoundManager.Effect.KONG);
                                }));
                        case PON -> entries.add(new BarEntry("碰", false,
                                () -> {
                                    resolveClaimsWindow(mj(), MahjongEngine.Claim.PON);
                                    SoundManager.play("mahjong", SoundManager.Effect.PON);
                                }));
                    }
                }
                if (!entries.isEmpty()) {
                    entries.add(new BarEntry("过 (P)", true,
                            () -> resolveClaimsWindow(mj(), null)));
                }
            }
            case ROB_WINDOW -> {
                if (!e.robOptions(0).isEmpty()) {
                    entries.add(new BarEntry("抢杠和", false,
                            () -> resolveRobWindow(mj(), MahjongEngine.Claim.WIN)));
                    entries.add(new BarEntry("过 (P)", true,
                            () -> resolveRobWindow(mj(), null)));
                }
            }
            default -> {
            }
        }
        barEntries = entries;
    }

    // ------------------------------------------------------------------
    // 文案 / 听牌提示 / 结算卡
    // ------------------------------------------------------------------

    @Override
    protected String[] levelSubs() {
        return new String[]{"新手 · 凭手感打", "熟手 · 会看番型", "老手 · 攻守兼备"};
    }

    @Override
    protected String statusText() {
        MahjongEngine e = mj();
        StringBuilder sb = new StringBuilder(e.wallRemaining() == 0 && !e.isOver()
                ? "余墙 0 · 末张待处理" : "余墙 " + e.wallRemaining());
        sb.append(" · ").append(e.ruleSet().label());
        if (phase() == Phase.PLAYING && !e.isOver()) {
            sb.append(e.turnSeat() == 0 ? " · 你的回合" : " · " + seatName(e.turnSeat()));
            if (e.turnSeat() == 0) {
                String info = handInfo(e);
                if (info != null) {
                    sb.append(" · ").append(info);
                }
                if (e.tsumoShape(0) && e.tsumoFans(0) < e.fanGate()) {
                    sb.append(" · 牌型已成，未满" + e.fanGate() + "番");
                }
            }
            if (e.phase() == MahjongEngine.Phase.WAIT_CLAIM && e.lastDiscardSeat() != 0
                    && e.winShapeOn(0, e.lastDiscardTile())
                    && e.winOn(0, e.lastDiscardTile()) < e.fanGate()) {
                sb.append(" · 牌型成立，未达到" + e.fanGate() + "番");
            }
        }
        return sb.toString();
    }

    /** 自己回合的向听/听牌提示（按局面缓存）。 */
    private String handInfo(MahjongEngine e) {
        String key = e.moveCount() + "|" + e.drawnTile() + "|" + e.phase();
        if (key.equals(infoKey)) {
            return infoText;
        }
        infoKey = key;
        infoText = computeHandInfo(e);
        return infoText;
    }

    private String computeHandInfo(MahjongEngine e) {
        int[] base = e.counts(0).clone();
        int meldN = e.melds(0).size();
        int best = 9;
        int[] bestCounts = null;
        if (e.drawnTile() >= 0) {             // 14 张：试每一张打出后的向听
            for (int t = 0; t < Tile.KINDS; t++) {
                if (base[t] == 0) {
                    continue;
                }
                base[t]--;
                int s = Shanten.shanten(base, meldN);
                base[t]++;
                if (s < best) {
                    best = s;
                    bestCounts = base.clone();
                }
            }
        } else {
            best = Shanten.shanten(base, meldN);
            bestCounts = base.clone();
        }
        if (best < 0) {
            return "和了?";
        }
        if (best > 0) {
            return "向听 " + best;
        }
        // 听牌：列出等牌（8 番门槛）
        List<Integer> waits = new ArrayList<>();
        int live = 0;
        for (int w = 0; w < Tile.KINDS; w++) {
            if (bestCounts[w] >= 4) {
                continue;
            }
            int[] c = bestCounts.clone();
            c[w]++;
            WinContext ctx = new WinContext(c, e.melds(0), w, false, false, false,
                    false, false, MahjongEngine.seatWind(0), Tile.WIND_E);
            if (FanScorer.score(ctx).total() >= e.fanGate()) {
                waits.add(w);
                live += 4 - usedVisible(e, w);
            }
        }
        if (waits.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder("听 ");
        for (int w : waits) {
            sb.append(Tile.of(w).token()).append(' ');
        }
        return sb.append("· 进张 ").append(live).toString();
    }

    private boolean isHumanTenpai(MahjongEngine e) {
        return e.phase() == MahjongEngine.Phase.WAIT_DISCARD
                && e.turnSeat() == 0
                && handInfo(e) != null
                && handInfo(e).startsWith("听牌");
    }

    private boolean isHumanTenpaiAfterDiscard(MahjongEngine e) {
        return e.phase() == MahjongEngine.Phase.WAIT_CLAIM
                && e.lastDiscardSeat() == 0
                && handInfo(e) != null
                && handInfo(e).startsWith("听牌");
    }

    /** 牌河 + 副露里已见张数（含自己手里的）。 */
    private int usedVisible(MahjongEngine e, int tile) {
        int n = 0;
        for (int s = 0; s < 4; s++) {
            for (int t : e.river(s)) {
                if (t == tile) {
                    n++;
                }
            }
        }
        for (int s = 0; s < 4; s++) {
            for (Meld m : e.melds(s)) {
                if (m.tile() == tile) {
                    n += switch (m.kind()) {
                        case KONG_OPEN, KONG_ADDED -> 4;
                        case KONG_CLOSED -> 2;
                        case PON -> 3;
                    };
                }
            }
        }
        return Math.min(n, 4);
    }

    @Override
    protected String overTitle() {
        MahjongEngine e = mj();
        if (e.wallGame()) {
            return "荒牌流局";
        }
        return seatName(e.winnerSeat()) + " 和了 · " + e.winTotal() + " 番"
                + (e.winTsumo() ? "（自摸）" : "");
    }

    @Override
    protected String overSub() {
        MahjongEngine e = mj();
        if (e.wallGame()) {
            return "荒牌流局 · 墙尽 · 无人和牌";
        }
        String how = e.winTsumo() ? "自摸"
                : "荣和 · 放炮 " + seatName(e.winDiscarder());
        int kong = 0;
        for (int p : e.kongPay()) {
            kong += Math.abs(p);
        }
        return how + (kong > 0 ? " · 杠钱已计入" : "");
    }

    /** 终局卡按钮区之下：番种明细 + 四家收支。 */
    private void drawSettlement(Graphics2D g2) {
        MahjongEngine e = mj();
        Rectangle card = cardRect();
        int cx = card.x + card.width / 2;
        double y = card.y + 232;
        g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
        if (e.wallGame()) {
            g2.setColor(new Color(210, 200, 180));
            drawCentered(g2, "四家亮牌 · 来世再战", cx, (int) y + 10);
            return;
        }
        List<WinResult.FanHit> fans = e.winResult().fans();
        int show = Math.min(fans.size(), 8);
        g2.setColor(Color.WHITE);
        for (int i = 0; i < show; i++) {
            WinResult.FanHit f = fans.get(i);
            drawCentered(g2, f.name() + "　" + f.points() + " 番", cx, (int) (y + i * 16));
        }
        if (fans.size() > 8) {
            g2.setColor(new Color(210, 200, 180));
            drawCentered(g2, "…共 " + fans.size() + " 项", cx, (int) (y + show * 16));
        }
        y += show * 16 + 10;
        g2.setColor(new Color(200, 180, 140));
        g2.drawLine(card.x + 24, (int) y, card.x + card.width - 24, (int) y);
        int[] pay = e.kongPay();
        StringBuilder sb = new StringBuilder();
        for (int s = 0; s < 4; s++) {
            if (s > 0) {
                sb.append("　");
            }
            sb.append(SEAT_NAMES[s]).append(pay[s] >= 0 ? " +" : " ").append(pay[s]);
        }
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        g2.setColor(new Color(255, 230, 190));
        drawCentered(g2, sb.toString(), cx, (int) y + 18);
    }
}
