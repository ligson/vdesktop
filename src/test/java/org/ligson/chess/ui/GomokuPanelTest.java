package org.ligson.chess.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.gomoku.GomokuEngine;
import org.ligson.chess.gomoku.GomokuGame;
import org.ligson.chess.go.GoGame;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 端到端（无头）测试：向面板派发鼠标/键盘事件，
 * 验证 大厅进入 -> 选难度 -> 人类落子 -> AI 应招 -> 悔棋 -> 终局覆盖层 -> 存档离场 全链路。
 */
class GomokuPanelTest {

    @TempDir
    Path dir;

    private App app;
    private SessionStore store;
    private SavePrompt.Choice promptChoice = SavePrompt.Choice.SAVE;

    private GomokuPanel newPanel() {
        store = new SessionStore(dir.resolve("sessions"));
        app = new App(List.of(new GomokuGame(), new GoGame()),
                Map.of("gomoku", new Profile(dir.resolve("gomoku.properties")),
                        "go", new Profile(dir.resolve("go.properties"))),
                store, panel -> promptChoice);
        app.enterGame("gomoku", null);
        return (GomokuPanel) app.currentPanel();
    }

    /** 15 路棋盘 548x548：三个难度按钮中心。 */
    private static final int[][] BUTTON_CENTERS = {{274, 204}, {274, 274}, {274, 344}};

    /** 终局覆盖层两个按钮（再来一局 / 换难度）的中心点。 */
    private static final int[][] OVER_BUTTON_CENTERS = {{274, 280}, {274, 344}};

    private GomokuEngine engineOf(GomokuPanel panel) {
        return (GomokuEngine) panel.engine();
    }

    private void click(GomokuPanel panel, int x, int y) {
        // 旧式构造器要靠 BUTTON1_MASK 才能把 button 设成 BUTTON1
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), InputEvent.BUTTON1_MASK, x, y, 1, false));
    }

    /**
     * 派发按键。注意不能走 panel.dispatchEvent —— Component.dispatchEventImpl
     * 会把 KeyEvent 交给 KeyboardFocusManager 按焦点链投递，无窗口焦点时事件被静默丢弃
     * （MouseEvent 有本地直投路径所以没事）。直接喂给面板注册的 KeyListener。
     */
    private void key(GomokuPanel panel, int keyCode) {
        KeyEvent e = new KeyEvent(panel, KeyEvent.KEY_PRESSED,
                System.currentTimeMillis(), 0, keyCode, (char) keyCode, KeyEvent.KEY_LOCATION_STANDARD);
        for (KeyListener kl : panel.getKeyListeners()) {
            kl.keyPressed(e);
        }
    }

    private void start(GomokuPanel panel, int levelIndex) {
        click(panel, BUTTON_CENTERS[levelIndex][0], BUTTON_CENTERS[levelIndex][1]);
    }

    /**
     * 下一局终局：人类在 A 列（第 4~8 行）连五获胜。
     * 前四子经引擎直放、第五子走真实点击 —— 全部点击的话，初级 AI 的噪声池
     * 偶尔会先抢走列上某点（人类落子后 AI 应在附近，目标点得分不低），
     * 被抢的点人类再点就无效，连五断掉。点击路径由其他用例覆盖，
     * 这里只需要确定性的终局来测覆盖层。
     */
    private void playToWin(GomokuPanel panel) {
        start(panel, 0);
        GomokuEngine board = engineOf(panel);
        for (int row = 3; row <= 6; row++) {
            board.place(StoneColor.BLACK, row, 0);
        }
        board.place(StoneColor.WHITE, 14, 14);   // 远处垫一子把轮回交还黑棋
        click(panel, 50, 50 + 7 * 32);   // 第五子 (7,0)，走 UI 落子 + 胜负判定
        assertTrue(panel.gameOver(), "连五后应进入终局");
    }

    @Test
    void chooserStartsGame() {
        GomokuPanel panel = newPanel();
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());
        assertNull(panel.currentLevel());

        // 选择层点空白处不开局
        click(panel, 5, 5);
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());

        start(panel, 0);
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        // 注意开局会换一个新 engine 实例，取引擎要现取
        assertEquals(0, engineOf(panel).moveCount());

        // 天元 (7,7) -> 像素 50 + 7*32 = 274
        click(panel, 274, 274);
        assertEquals(2, engineOf(panel).moveCount());
    }

    @Test
    void advancedChooserPicksAdvanced() {
        GomokuPanel panel = newPanel();
        start(panel, 2);
        assertEquals(AiLevel.ADVANCED, panel.currentLevel());
    }

    @Test
    void humanClickPlacesStoneAndAiResponds() {
        GomokuPanel panel = newPanel();
        start(panel, 1);
        click(panel, 274, 274);   // 天元 (7,7)

        GomokuEngine board = engineOf(panel);
        assertEquals(2, board.moveCount(), "人类一手 + AI 应招一手");
        Stone human = board.moves().get(0);
        assertEquals(StoneColor.BLACK, human.color());
        assertEquals(7, human.row());
        assertEquals(7, human.col());
        Stone ai = board.moves().get(1);
        assertEquals(StoneColor.WHITE, ai.color());
        assertTrue(Math.abs(ai.row() - 7) <= 2 && Math.abs(ai.col() - 7) <= 2,
                "AI 应招靠近人类落子, 实际: " + ai);
    }

    @Test
    void clickSlightlyOffCenterStillPlaces() {
        // 偏差 (15,15)，仍在 (7,7) 的格内 -> 四舍五入落最近交叉点
        GomokuPanel panel = newPanel();
        start(panel, 0);
        click(panel, 289, 289);
        assertEquals(2, engineOf(panel).moveCount());
        Stone human = engineOf(panel).moves().get(0);
        assertEquals(7, human.row());
        assertEquals(7, human.col());
    }

    @Test
    void clickOffBoardDoesNothing() {
        GomokuPanel panel = newPanel();
        start(panel, 0);
        click(panel, 5, 5);           // 留白区域
        click(panel, 2274, 274);      // 棋盘外
        assertEquals(0, engineOf(panel).moveCount());
    }

    @Test
    void clickOnOccupiedPointDoesNothing() {
        GomokuPanel panel = newPanel();
        start(panel, 0);
        click(panel, 274, 274);
        int count = engineOf(panel).moveCount();
        click(panel, 274, 274);   // 再点同一点（此时该人类走，但点已被占）
        assertEquals(count, engineOf(panel).moveCount());
    }

    @Test
    void paintsInBothPhases() {
        // 回归：选择层阶段 level 为 null，paint 不能 NPE
        GomokuPanel panel = newPanel();
        panel.setSize(548, 548);
        BufferedImage img = new BufferedImage(548, 548, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        panel.paint(g);              // CHOOSING
        start(panel, 0);
        panel.paint(g);              // PLAYING（状态栏画 level.label()）
        g.dispose();
    }

    @Test
    void overOverlayRematchRestartsSameLevel() {
        GomokuPanel panel = newPanel();
        playToWin(panel);

        click(panel, OVER_BUTTON_CENTERS[0][0], OVER_BUTTON_CENTERS[0][1]);   // 再来一局
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, engineOf(panel).moveCount());
        assertFalse(panel.gameOver());
    }

    @Test
    void overOverlayChangeDifficultyGoesBackToChooser() {
        GomokuPanel panel = newPanel();
        playToWin(panel);

        click(panel, OVER_BUTTON_CENTERS[1][0], OVER_BUTTON_CENTERS[1][1]);   // 换难度
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());
        assertEquals(0, engineOf(panel).moveCount());
    }

    @Test
    void rKeyRematchesAfterGameOver() {
        GomokuPanel panel = newPanel();
        playToWin(panel);

        key(panel, KeyEvent.VK_R);
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, engineOf(panel).moveCount());
    }

    @Test
    void paintsInOverPhase() {
        GomokuPanel panel = newPanel();
        panel.setSize(548, 548);
        playToWin(panel);
        BufferedImage img = new BufferedImage(548, 548, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        panel.paint(g);
        g.dispose();
    }

    @Test
    void f1GoesBackToChooser() {
        GomokuPanel panel = newPanel();
        start(panel, 1);
        click(panel, 274, 274);
        assertEquals(2, engineOf(panel).moveCount());
        key(panel, KeyEvent.VK_F1);
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());
        assertEquals(0, engineOf(panel).moveCount());
    }

    @Test
    void f2UndoesBackToHumanTurn() {
        GomokuPanel panel = newPanel();
        start(panel, 1);
        click(panel, 274, 274);
        assertEquals(2, engineOf(panel).moveCount());
        key(panel, KeyEvent.VK_F2);
        assertEquals(0, engineOf(panel).moveCount(), "悔棋应退到该人类走");
        assertEquals(StoneColor.BLACK, engineOf(panel).currentTurn());
    }

    @Test
    void leaveToLobbySavesSession() {
        GomokuPanel panel = newPanel();
        start(panel, 0);
        click(panel, 274, 274);   // 人类 + AI 两手

        panel.leaveToLobby();     // prompt = SAVE
        assertNull(app.currentPanel(), "应已回大厅");
        SavedSession s = store.load("gomoku");
        assertNotNull(s, "离开时应写存档");
        assertEquals(2, s.tokens().size());
        assertEquals("BEGINNER", s.level());

        // 大厅"继续"回来 -> 进度原样恢复
        app.enterGame("gomoku", s);
        GomokuPanel resumed = (GomokuPanel) app.currentPanel();
        assertEquals(GameHostPanel.Phase.PLAYING, resumed.phase());
        assertEquals(AiLevel.BEGINNER, resumed.currentLevel());
        assertEquals(2, engineOf(resumed).moveCount());
        assertEquals(StoneColor.BLACK, engineOf(resumed).currentTurn(), "接着该人类走");
        assertEquals(StoneColor.BLACK, engineOf(resumed).stoneAt(7, 7));
    }

    @Test
    void lobbyButtonClickLeavesToLobby() {
        GomokuPanel panel = newPanel();
        start(panel, 0);
        click(panel, 274, 274);
        // 右上角"回大厅"按钮中心：(548-36-10+18, 10+18) = (520, 28)
        click(panel, 520, 28);
        assertNull(app.currentPanel());
        assertNotNull(store.load("gomoku"));
    }
}