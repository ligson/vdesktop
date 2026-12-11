package org.ligson.chess.ui;

import org.junit.jupiter.api.Test;
import org.ligson.chess.ai.AiLevel;
import org.ligson.chess.model.Board;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.image.BufferedImage;
import java.awt.event.KeyListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 端到端（无头）测试：向面板派发鼠标/键盘事件，验证选择难度 -> 人类落子 -> AI 应招 -> 悔棋整条链路。
 */
class GamePanelTest {

    /** 三个难度按钮的中心点（与 GamePanel 的按钮几何一致）。 */
    private static final int[][] BUTTON_CENTERS = {{338, 268}, {338, 338}, {338, 408}};

    private static Board boardOf(GamePanel panel) throws Exception {
        Field f = GamePanel.class.getDeclaredField("board");
        f.setAccessible(true);
        return (Board) f.get(panel);
    }

    private void click(GamePanel panel, int x, int y) {
        // 旧式构造器要靠 BUTTON1_MASK 才能把 button 设成 BUTTON1
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), InputEvent.BUTTON1_MASK, x, y, 1, false));
    }

    /**
     * 派发按键。注意不能走 panel.dispatchEvent —— Component.dispatchEventImpl
     * 会把 KeyEvent 交给 KeyboardFocusManager 按焦点链投递，无窗口焦点时事件被静默丢弃
     * （MouseEvent 有本地直投路径所以没事）。直接喂给面板注册的 KeyListener。
     */
    private void key(GamePanel panel, int keyCode) {
        KeyEvent e = new KeyEvent(panel, KeyEvent.KEY_PRESSED,
                System.currentTimeMillis(), 0, keyCode, (char) keyCode, KeyEvent.KEY_LOCATION_STANDARD);
        for (KeyListener kl : panel.getKeyListeners()) {
            kl.keyPressed(e);
        }
    }

    private void start(GamePanel panel, int levelIndex) {
        click(panel, BUTTON_CENTERS[levelIndex][0], BUTTON_CENTERS[levelIndex][1]);
    }

    @Test
    void chooserStartsGame() throws Exception {
        GamePanel panel = new GamePanel();
        Board board = boardOf(panel);
        assertEquals(GamePanel.Phase.CHOOSING, panel.phase());
        assertNull(panel.currentLevel());

        // 选择层点空白处不开局
        click(panel, 5, 5);
        assertEquals(GamePanel.Phase.CHOOSING, panel.phase());

        start(panel, 0);
        assertEquals(GamePanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, board.moveCount());

        // 落子 -> AI 应招
        click(panel, 338, 338);
        assertEquals(2, board.moveCount());
    }

    @Test
    void advancedChooserPicksAdvanced() throws Exception {
        GamePanel panel = new GamePanel();
        start(panel, 2);
        assertEquals(AiLevel.ADVANCED, panel.currentLevel());
    }

    @Test
    void humanClickPlacesStoneAndAiResponds() throws Exception {
        GamePanel panel = new GamePanel();
        Board board = boardOf(panel);
        start(panel, 1);

        // 天元 (9,9) -> 像素 50 + 9*32 = 338
        click(panel, 338, 338);

        assertEquals(2, board.moveCount(), "人类一手 + AI 应招一手");
        Stone human = board.moves().get(0);
        assertEquals(StoneColor.BLACK, human.color());
        assertEquals(9, human.row());
        assertEquals(9, human.col());
        Stone ai = board.moves().get(1);
        assertEquals(StoneColor.WHITE, ai.color());
        assertTrue(Math.abs(ai.row() - 9) <= 2 && Math.abs(ai.col() - 9) <= 2,
                "AI 应招靠近人类落子, 实际: " + ai);
    }

    @Test
    void clickSlightlyOffCenterStillPlaces() throws Exception {
        // 偏差 (15,15)，距离 21.2 > 旧的 CELL/2 容差，但仍在 (9,9) 的格内
        GamePanel panel = new GamePanel();
        Board board = boardOf(panel);
        start(panel, 0);
        click(panel, 353, 353);
        assertEquals(2, board.moveCount(), "格内任意点都应落到最近交叉点");
        Stone human = board.moves().get(0);
        assertEquals(9, human.row());
        assertEquals(9, human.col());
    }

    @Test
    void clickOffBoardDoesNothing() throws Exception {
        GamePanel panel = new GamePanel();
        Board board = boardOf(panel);
        start(panel, 0);
        click(panel, 5, 5);   // 留白区域
        click(panel, 338 + 2000, 338); // 棋盘外
        assertEquals(0, board.moveCount());
    }

    @Test
    void clickOnOccupiedPointDoesNothing() throws Exception {
        GamePanel panel = new GamePanel();
        Board board = boardOf(panel);
        start(panel, 0);
        click(panel, 338, 338);
        int count = board.moveCount();
        click(panel, 338, 338);   // 再点同一点（此时该人类走，但点已被占）
        assertEquals(count, board.moveCount());
    }

    @Test
    void paintsInBothPhases() throws Exception {
        // 回归：选择层阶段 level 为 null，paint 不能 NPE
        GamePanel panel = new GamePanel();
        panel.setSize(708, 708);
        BufferedImage img = new BufferedImage(708, 708, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        panel.paint(g);              // CHOOSING
        start(panel, 0);
        panel.paint(g);              // PLAYING（状态栏画 level.label()）
        g.dispose();
    }

    @Test
    void f1GoesBackToChooser() throws Exception {
        GamePanel panel = new GamePanel();
        Board board = boardOf(panel);
        start(panel, 1);
        click(panel, 338, 338);
        assertEquals(2, board.moveCount());
        key(panel, KeyEvent.VK_F1);
        assertEquals(GamePanel.Phase.CHOOSING, panel.phase());
        assertEquals(0, board.moveCount());
    }
}