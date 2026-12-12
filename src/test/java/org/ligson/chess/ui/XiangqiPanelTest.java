package org.ligson.chess.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.model.StoneColor;
import org.ligson.chess.xiangqi.XiangqiEngine;
import org.ligson.chess.xiangqi.XiangqiEngine.Kind;
import org.ligson.chess.xiangqi.XiangqiEngine.Piece;
import org.ligson.chess.xiangqi.XiangqiGame;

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
 * 象棋面板端到端（无头）：420x480 几何、两段式走子、脚本将死、悔棋、存档恢复。
 * 交叉点 (row, col) -> 像素 (50 + 40*col, 50 + 40*row)；底部多 20px 留白给中文数字坐标。
 */
class XiangqiPanelTest {

    /** 棋盘 420x480：三个难度按钮中心。 */
    private static final int[][] BUTTON_CENTERS = {{210, 170}, {210, 240}, {210, 310}};

    /** 终局覆盖层两个按钮（再来一局 / 换难度）中心。 */
    private static final int[][] OVER_BUTTON_CENTERS = {{210, 246}, {210, 310}};

    @TempDir
    Path dir;

    private App app;
    private SessionStore store;
    private Profile profile;
    private SavePrompt.Choice promptChoice = SavePrompt.Choice.SAVE;

    private XiangqiPanel newPanel() {
        store = new SessionStore(dir.resolve("sessions"));
        profile = new Profile(dir.resolve("xiangqi.properties"));
        app = new App(List.of(new XiangqiGame()),
                Map.of("xiangqi", profile),
                store, panel -> promptChoice);
        app.enterGame("xiangqi", null);
        return (XiangqiPanel) app.currentPanel();
    }

    private XiangqiEngine xqOf(XiangqiPanel panel) {
        return (XiangqiEngine) panel.engine();
    }

    private static int[] pt(int row, int col) {
        return new int[]{50 + 40 * col, 50 + 40 * row};
    }

    private void click(XiangqiPanel panel, int row, int col) {
        int[] xy = pt(row, col);
        clickXY(panel, xy[0], xy[1]);
    }

    private void clickXY(XiangqiPanel panel, int x, int y) {
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), InputEvent.BUTTON1_MASK, x, y, 1, false));
    }

    private void key(XiangqiPanel panel, int keyCode) {
        KeyEvent e = new KeyEvent(panel, KeyEvent.KEY_PRESSED,
                System.currentTimeMillis(), 0, keyCode, (char) keyCode, KeyEvent.KEY_LOCATION_STANDARD);
        for (KeyListener kl : panel.getKeyListeners()) {
            kl.keyPressed(e);
        }
    }

    private void start(XiangqiPanel panel, int levelIndex) {
        clickXY(panel, BUTTON_CENTERS[levelIndex][0], BUTTON_CENTERS[levelIndex][1]);
    }

    @Test
    void chooserStartsGame() {
        XiangqiPanel panel = newPanel();
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());
        clickXY(panel, 5, 5);
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());

        start(panel, 0);
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, xqOf(panel).moveCount());
        assertEquals(420, panel.boardW());
        assertEquals(480, panel.boardH());
    }

    @Test
    void twoClickMoveAndAiResponds() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 7, 1);    // 选红炮
        click(panel, 7, 5);    // 平到河口
        XiangqiEngine g = xqOf(panel);
        assertEquals(2, g.moveCount(), "人类一手 + AI 应招");
        assertEquals(new Piece(XiangqiEngine.RED, Kind.CANNON), g.pieceAt(7, 5));
        assertNull(g.pieceAt(7, 1));
    }

    @Test
    void clickOwnPieceSelectsAndReselects() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 9, 0);    // 选边车（伪合法只有两格）
        click(panel, 9, 1);    // 改选边马
        click(panel, 7, 2);    // 马来一跳 (9,1)->(7,2)：马腿 (8,1) 空
        assertEquals(2, xqOf(panel).moveCount());
        assertEquals(new Piece(XiangqiEngine.RED, Kind.KNIGHT), xqOf(panel).pieceAt(7, 2));
    }

    @Test
    void clickSamePointDeselects() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 7, 1);
        click(panel, 7, 1);    // 取消选择
        click(panel, 7, 5);    // 没选子的落点点击 -> 应无视
        assertEquals(0, xqOf(panel).moveCount(), "取消后点目标不该走子");
        click(panel, 7, 1);    // 重新选
        click(panel, 7, 5);
        assertEquals(2, xqOf(panel).moveCount());
    }

    @Test
    void illegalTargetKeepsSelection() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 7, 1);    // 选红炮
        click(panel, 5, 5);    // 不在炮 line 上 -> 去不了，选择保留
        assertEquals(0, xqOf(panel).moveCount());
        click(panel, 7, 5);    // 直接换合法目标
        assertEquals(2, xqOf(panel).moveCount());
    }

    @Test
    void clickingEnemyPieceNotices() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 2, 1);    // 黑炮：不是自己的子
        click(panel, 2, 2);    // 没选中，落点无效
        assertEquals(0, xqOf(panel).moveCount());
    }

    @Test
    void scriptedCheckmateEndsGame() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        XiangqiEngine g = xqOf(panel);
        g.clear();
        g.place(new Piece(XiangqiEngine.RED, Kind.KING), 9, 3);
        g.place(new Piece(XiangqiEngine.RED, Kind.ROOK), 1, 2);
        g.place(new Piece(XiangqiEngine.RED, Kind.ROOK), 5, 0);
        g.place(new Piece(XiangqiEngine.BLACKSIDE, Kind.KING), 0, 4);

        click(panel, 5, 0);    // 选左下的红车
        click(panel, 0, 0);    // 车沉底 -> 将军，黑将三路全封
        assertTrue(panel.gameOver(), "双车错应成杀");
        assertTrue(g.isOver());
        assertEquals("红胜 · 将死", panel.overTitle());
        assertEquals(1, profile.games());
        assertEquals(1, profile.humanWins());
    }

    @Test
    void undoF2BackToHuman() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 7, 1);
        click(panel, 7, 5);
        assertEquals(2, xqOf(panel).moveCount());
        key(panel, KeyEvent.VK_F2);
        assertEquals(0, xqOf(panel).moveCount(), "悔棋应退到该人类走");
        assertEquals(StoneColor.BLACK, xqOf(panel).currentTurn());
    }

    @Test
    void overOverlayRematchRestarts() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        XiangqiEngine g = xqOf(panel);
        g.clear();
        g.place(new Piece(XiangqiEngine.RED, Kind.KING), 9, 3);
        g.place(new Piece(XiangqiEngine.RED, Kind.ROOK), 1, 2);
        g.place(new Piece(XiangqiEngine.RED, Kind.ROOK), 5, 0);
        g.place(new Piece(XiangqiEngine.BLACKSIDE, Kind.KING), 0, 4);
        click(panel, 5, 0);
        click(panel, 0, 0);
        assertTrue(panel.gameOver());

        clickXY(panel, OVER_BUTTON_CENTERS[0][0], OVER_BUTTON_CENTERS[0][1]);   // 再来一局
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(0, xqOf(panel).moveCount());
        assertFalse(panel.gameOver());
        assertEquals(new Piece(XiangqiEngine.RED, Kind.CANNON), xqOf(panel).pieceAt(7, 1),
                "重开应回到标准摆法");
    }

    /** 窗口拉大后棋盘等比缩放：2 倍尺寸下点击坐标也要落在同一交叉点。 */
    @Test
    void scaledWindowClicksHitBoard() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        panel.setSize(840, 960);          // 恰好 2 倍设计尺寸
        int[] a = pt(7, 1);
        int[] b = pt(7, 5);
        clickXY(panel, a[0] * 2, a[1] * 2);   // 选红炮
        clickXY(panel, b[0] * 2, b[1] * 2);   // 平到 (7,5)
        assertEquals(2, xqOf(panel).moveCount());
        assertEquals(new Piece(XiangqiEngine.RED, Kind.CANNON), xqOf(panel).pieceAt(7, 5));

        // 选难度覆盖层同理：换尺寸后按钮中心跟着缩放
        panel.setSize(1260, 1440);        // 3 倍
        panel.backToChooser();
        int[] lv = BUTTON_CENTERS[1];
        clickXY(panel, lv[0] * 3, lv[1] * 3);
        assertEquals(AiLevel.INTERMEDIATE, panel.currentLevel());
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
    }

    @Test
    void paintsInBothPhases() {
        XiangqiPanel panel = newPanel();
        panel.setSize(420, 480);
        BufferedImage img = new BufferedImage(420, 480, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        panel.paint(g);              // CHOOSING
        start(panel, 0);
        click(panel, 7, 1);          // 选中态（高亮 + 落点）
        panel.paint(g);
        click(panel, 7, 5);          // PLAYING
        panel.paint(g);
        g.dispose();
    }

    @Test
    void leaveToLobbySavesSessionAndResumes() {
        XiangqiPanel panel = newPanel();
        start(panel, 0);
        click(panel, 7, 1);
        click(panel, 7, 5);

        panel.leaveToLobby();     // prompt = SAVE
        assertNull(app.currentPanel());
        SavedSession s = store.load("xiangqi");
        assertNotNull(s);
        assertEquals(2, s.tokens().size());

        app.enterGame("xiangqi", s);
        XiangqiPanel resumed = (XiangqiPanel) app.currentPanel();
        assertEquals(GameHostPanel.Phase.PLAYING, resumed.phase());
        assertEquals(AiLevel.BEGINNER, resumed.currentLevel());
        assertEquals(2, xqOf(resumed).moveCount());
        assertEquals(new Piece(XiangqiEngine.RED, Kind.CANNON), xqOf(resumed).pieceAt(7, 5));
        assertEquals(StoneColor.BLACK, xqOf(resumed).currentTurn(), "接着该人类走");
    }
}