package org.ligson.chess.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.go.GoEngine;
import org.ligson.chess.go.GoGame;
import org.ligson.chess.gomoku.GomokuGame;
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
 * 围棋面板端到端（无头）测试：19 路几何、落子+AI 应招、pass 终局数子、悔棋、存档恢复。
 */
class GoPanelTest {

    private static final StoneColor B = StoneColor.BLACK;
    private static final StoneColor W = StoneColor.WHITE;

    @TempDir
    Path dir;

    private App app;
    private SessionStore store;
    private Profile profile;
    private SavePrompt.Choice promptChoice = SavePrompt.Choice.SAVE;

    private GoPanel newPanel() {
        store = new SessionStore(dir.resolve("sessions"));
        profile = new Profile(dir.resolve("go.properties"));
        app = new App(List.of(new GomokuGame(), new GoGame()),
                Map.of("gomoku", new Profile(dir.resolve("gomoku.properties")), "go", profile),
                store, panel -> promptChoice);
        app.enterGame("go", null);
        return (GoPanel) app.currentPanel();
    }

    /** 19 路棋盘 676x676：三个难度按钮中心。 */
    private static final int[][] BUTTON_CENTERS = {{338, 268}, {338, 338}, {338, 408}};

    /** 终局覆盖层两个按钮（再来一局 / 换难度）的中心点。 */
    private static final int[][] OVER_BUTTON_CENTERS = {{338, 344}, {338, 408}};

    /** 状态条右侧"停一手"按钮中心。 */
    private static final int[] PASS_BTN = {610, 654};

    private GoEngine goOf(GoPanel panel) {
        return (GoEngine) panel.engine();
    }

    private void click(GoPanel panel, int x, int y) {
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), InputEvent.BUTTON1_MASK, x, y, 1, false));
    }

    private void key(GoPanel panel, int keyCode) {
        KeyEvent e = new KeyEvent(panel, KeyEvent.KEY_PRESSED,
                System.currentTimeMillis(), 0, keyCode, (char) keyCode, KeyEvent.KEY_LOCATION_STANDARD);
        for (KeyListener kl : panel.getKeyListeners()) {
            kl.keyPressed(e);
        }
    }

    private void start(GoPanel panel, int levelIndex) {
        click(panel, BUTTON_CENTERS[levelIndex][0], BUTTON_CENTERS[levelIndex][1]);
    }

    @Test
    void chooserStartsGame() {
        GoPanel panel = newPanel();
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());
        click(panel, 5, 5);
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());

        start(panel, 0);
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, goOf(panel).moveCount());
    }

    @Test
    void humanClickPlacesStoneAndAiResponds() {
        GoPanel panel = newPanel();
        start(panel, 1);
        click(panel, 338, 338);   // 天元 (9,9)

        GoEngine g = goOf(panel);
        assertEquals(2, g.moveCount(), "人类一手 + AI 应招一手");
        assertFalse(g.historyMoves().get(0).pass());
        assertEquals(B, g.stoneAt(9, 9));
        boolean aiNear = false;
        for (int r = 7; r <= 11 && !aiNear; r++) {
            for (int c = 7; c <= 11; c++) {
                if (g.stoneAt(r, c) == W) {
                    aiNear = true;
                    break;
                }
            }
        }
        assertTrue(aiNear, "AI 应招应在人类落子附近 (radius 2)");
    }

    @Test
    void occupiedClickDoesNothing() {
        GoPanel panel = newPanel();
        start(panel, 0);
        click(panel, 338, 338);
        int count = goOf(panel).moveCount();
        click(panel, 338, 338);   // 此时该白（AI）走/人类再点 -> 不动
        assertEquals(count, goOf(panel).moveCount());
    }

    @Test
    void passTwiceEndsGameAndScores() {
        GoPanel panel = newPanel();
        start(panel, 0);
        // 空盘双方连续 pass -> 终局数子：黑 0，白 0+贴目 7.5
        click(panel, PASS_BTN[0], PASS_BTN[1]);
        assertTrue(panel.gameOver(), "双 pass 应终局");
        assertTrue(goOf(panel).isOver());
        assertEquals("白胜 7.5 子", panel.overTitle());
        assertEquals(1, profile.games(), "终局应记入画像");
        assertEquals(0, profile.humanWins());
    }

    @Test
    void passKeyPWorks() {
        GoPanel panel = newPanel();
        start(panel, 0);
        key(panel, KeyEvent.VK_P);
        assertTrue(panel.gameOver());
        assertEquals("白胜 7.5 子", panel.overTitle());
    }

    @Test
    void passWithAiOnBoardDoesNotEnd() {
        GoPanel panel = newPanel();
        start(panel, 0);
        click(panel, 338, 338);          // 人类天元 + AI 应招
        assertEquals(2, goOf(panel).moveCount());
        click(panel, PASS_BTN[0], PASS_BTN[1]);   // 人类 pass，AI 有候选 -> 应招
        assertFalse(panel.gameOver());
        assertEquals(4, goOf(panel).moveCount(), "2 手 + 人类 pass + AI 应招");
        assertEquals(0, goOf(panel).passCount(), "AI 落子后 pass 计数清零");
        assertEquals(B, goOf(panel).currentTurn());
    }

    @Test
    void undoF2() {
        GoPanel panel = newPanel();
        start(panel, 0);
        click(panel, 338, 338);
        assertEquals(2, goOf(panel).moveCount());
        key(panel, KeyEvent.VK_F2);
        assertEquals(0, goOf(panel).moveCount(), "悔棋应退到该人类走");
        assertEquals(B, goOf(panel).currentTurn());
    }

    @Test
    void overOverlayRematchRestarts() {
        GoPanel panel = newPanel();
        start(panel, 0);
        click(panel, PASS_BTN[0], PASS_BTN[1]);
        assertTrue(panel.gameOver());

        click(panel, OVER_BUTTON_CENTERS[0][0], OVER_BUTTON_CENTERS[0][1]);   // 再来一局
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, goOf(panel).moveCount());
        assertFalse(panel.gameOver());
    }

    @Test
    void paintsInBothPhases() {
        GoPanel panel = newPanel();
        panel.setSize(676, 676);
        BufferedImage img = new BufferedImage(676, 676, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        panel.paint(g);              // CHOOSING
        start(panel, 0);
        panel.paint(g);              // PLAYING（pass 按钮 + 状态条）
        g.dispose();
    }

    @Test
    void leaveToLobbySavesSessionAndResumes() {
        GoPanel panel = newPanel();
        start(panel, 0);
        click(panel, 338, 338);   // 人类 + AI 两手

        panel.leaveToLobby();     // prompt = SAVE
        assertNull(app.currentPanel());
        SavedSession s = store.load("go");
        assertNotNull(s);
        assertEquals(2, s.tokens().size());

        app.enterGame("go", s);
        GoPanel resumed = (GoPanel) app.currentPanel();
        assertEquals(GameHostPanel.Phase.PLAYING, resumed.phase());
        assertEquals(AiLevel.BEGINNER, resumed.currentLevel());
        assertEquals(2, goOf(resumed).moveCount());
        assertEquals(B, goOf(resumed).stoneAt(9, 9));
        assertEquals(B, goOf(resumed).currentTurn(), "接着该人类走");
    }
}