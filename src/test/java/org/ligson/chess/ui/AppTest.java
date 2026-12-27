package org.ligson.chess.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.go.GoGame;
import org.ligson.chess.gomoku.GomokuGame;
import org.ligson.chess.update.UpdateService;
import org.ligson.chess.xiangqi.XiangqiGame;

import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 应用壳测试：大厅按钮进棋种、切换棋种 + 保存询问（注入 SavePrompt，不弹真对话框）、
 * 继续恢复、终局离场不问。
 */
class AppTest {

    @TempDir
    Path dir;

    private SessionStore store;
    private App app;
    private SavePrompt.Choice promptChoice = SavePrompt.Choice.SAVE;
    private GameHostPanel askedPanel;

    private App newApp() {
        store = new SessionStore(dir.resolve("sessions"));
        app = new App(List.of(new GomokuGame(), new GoGame(), new XiangqiGame()),
                Map.of("gomoku", new Profile(dir.resolve("gomoku.properties")),
                        "go", new Profile(dir.resolve("go.properties")),
                        "xiangqi", new Profile(dir.resolve("xiangqi.properties"))),
                store, panel -> {
                    askedPanel = panel;
                    return promptChoice;
                });
        app.toLobby();
        return app;
    }

    /** 大厅卡片按钮中心：第 0 张卡（五子棋）y=225，第 1 张（围棋）y=399，第 2 张（象棋）y=573；左新开局/右继续。 */
    private static final int GOMOKU_NEW = 454, GOMOKU_CONT = 610, CARD_Y_GOMOKU = 225;
    private static final int GO_NEW = 454, GO_CONT = 610, CARD_Y_GO = 399;
    private static final int XIANGQI_NEW = 454, XIANGQI_CONT = 610, CARD_Y_XIANGQI = 573;

    private void click(int x, int y) {
        app.lobby().dispatchEvent(new MouseEvent(app.lobby(), MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), InputEvent.BUTTON1_MASK, x, y, 1, false));
    }

    private void clickPanel(GameHostPanel panel, int x, int y) {
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), InputEvent.BUTTON1_MASK, x, y, 1, false));
    }

    private GomokuPanel startGomoku() {
        click(GOMOKU_NEW, CARD_Y_GOMOKU);
        GomokuPanel panel = (GomokuPanel) app.currentPanel();
        clickPanel(panel, 274, 204);   // 初级
        return panel;
    }

    private GoPanel startGo() {
        click(GO_NEW, CARD_Y_GO);
        GoPanel panel = (GoPanel) app.currentPanel();
        clickPanel(panel, 338, 268);   // 初级
        return panel;
    }

    @Test
    void lobbyNewGameEntersChooser() {
        newApp();
        click(GOMOKU_NEW, CARD_Y_GOMOKU);
        assertNotNull(app.currentPanel());
        assertEquals("gomoku", app.currentPanel().game().id());
        assertEquals(GameHostPanel.Phase.CHOOSING, app.currentPanel().phase());
    }

    @Test
    void lobbyContinueWithoutSessionDoesNothing() {
        newApp();
        click(GO_CONT, CARD_Y_GO);
        assertNull(app.currentPanel(), "无存档点继续应该没反应");
    }

    @Test
    void lobbyContinueOpensSavedSession() {
        newApp();
        store.save(new SavedSession("go", "BEGINNER", List.of("9.9", "9.10"), 1L));
        click(GO_CONT, CARD_Y_GO);
        GoPanel panel = (GoPanel) app.currentPanel();
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());
        assertEquals(org.ligson.chess.core.AiLevel.BEGINNER, panel.currentLevel());
        assertEquals(2, panel.engine().moveCount());
    }

    @Test
    void switchBetweenGamesWithSave() {
        newApp();
        // 五子棋玩两手 -> 回大厅（保存）
        GomokuPanel gomoku = startGomoku();
        clickPanel(gomoku, 274, 274);
        assertEquals(2, gomoku.engine().moveCount());
        gomoku.leaveToLobby();
        assertSame(gomoku, askedPanel);
        assertNull(app.currentPanel());
        assertEquals(2, store.load("gomoku").tokens().size());

        // 进围棋玩两手 -> 回大厅（保存）
        GoPanel go = startGo();
        clickPanel(go, 338, 338);
        go.leaveToLobby();
        assertEquals(2, store.load("go").tokens().size());

        // 五子棋那份还在，恢复后接着玩
        app.enterGame("gomoku", store.load("gomoku"));
        GomokuPanel resumed = (GomokuPanel) app.currentPanel();
        assertEquals(GameHostPanel.Phase.PLAYING, resumed.phase());
        assertEquals(2, resumed.engine().moveCount());
        assertEquals(org.ligson.chess.model.StoneColor.BLACK, resumed.engine().currentTurn());
    }

    @Test
    void leavePromptStayKeepsPlaying() {
        newApp();
        promptChoice = SavePrompt.Choice.STAY;
        GomokuPanel panel = startGomoku();
        clickPanel(panel, 274, 274);
        panel.leaveToLobby();
        assertSame(panel, app.currentPanel(), "选留下应还在棋盘上");
        assertNull(store.load("gomoku"), "留下不该写存档");
    }

    @Test
    void leavePromptDiscardDropsSession() {
        newApp();
        // 先存一份旧进度
        store.save(new SavedSession("gomoku", "BEGINNER", List.of("7.7"), 1L));
        promptChoice = SavePrompt.Choice.DISCARD;
        GomokuPanel panel = startGomoku();   // startGame 已作废旧档
        clickPanel(panel, 274, 274);
        panel.leaveToLobby();
        assertNull(app.currentPanel());
        assertNull(store.load("gomoku"), "不保存离开应删掉存档");
    }

    @Test
    void lobbyXiangqiNewGamePlaysAndSaves() {
        newApp();
        click(XIANGQI_NEW, CARD_Y_XIANGQI);
        XiangqiPanel panel = (XiangqiPanel) app.currentPanel();
        assertEquals("xiangqi", panel.game().id());
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());

        clickPanel(panel, 210, 160);   // 初级
        assertEquals(GameHostPanel.Phase.PLAYING, panel.phase());

        clickPanel(panel, 90, 330);    // 选红炮 (7,1)
        clickPanel(panel, 250, 330);   // 平到 (7,5)
        assertEquals(2, panel.engine().moveCount());

        panel.leaveToLobby();          // SAVE
        assertEquals(2, store.load("xiangqi").tokens().size());
    }

    /** 菜单栏动作：大厅空转、悔棋、切难度重开、回选择层、回大厅。 */
    @Test
    void menuActionsDriveTheCurrentGame() {
        newApp();
        assertNotNull(app.buildMenuBar());
        app.menuUndo();
        app.menuLeave();                       // 大厅里没有对局，空转不炸

        startGomoku();
        GomokuPanel panel = (GomokuPanel) app.currentPanel();
        clickPanel(panel, 274, 274);           // 人 + 电脑各一手
        assertEquals(2, panel.engine().moveCount());

        app.menuUndo();
        assertEquals(0, panel.engine().moveCount(), "悔棋应退到该人类走");

        app.menuSetLevel(org.ligson.chess.core.AiLevel.INTERMEDIATE);
        assertEquals(org.ligson.chess.core.AiLevel.INTERMEDIATE, panel.currentLevel());
        assertEquals(0, panel.engine().moveCount(), "菜单换难度应重开");

        app.menuNewGame();
        assertEquals(GameHostPanel.Phase.CHOOSING, panel.phase());

        app.menuLeave();
        assertNull(app.currentPanel());
    }

    /** "帮助"菜单：检查更新 / 关于，动作打到注入的 UpdateService（不真打 GitHub）。 */
    @Test
    void helpMenuChecksUpdatesAndShowsAbout() {
        FakeUpdater fake = new FakeUpdater();
        App a = new App(List.of(new GomokuGame(), new GoGame(), new XiangqiGame()),
                Map.of("gomoku", new Profile(dir.resolve("gomoku.properties")),
                        "go", new Profile(dir.resolve("go.properties")),
                        "xiangqi", new Profile(dir.resolve("xiangqi.properties"))),
                new SessionStore(dir.resolve("sessions")),
                panel -> SavePrompt.Choice.DISCARD,
                fake);

        JMenuBar bar = a.buildMenuBar();
        assertEquals(4, bar.getMenuCount());
        JMenu help = bar.getMenu(3);
        assertEquals("帮助", help.getText());
        assertEquals(2, help.getMenuComponentCount());
        assertEquals("检查更新…", ((JMenuItem) help.getMenuComponent(0)).getText());
        assertEquals("关于手谈", ((JMenuItem) help.getMenuComponent(1)).getText());

        a.menuCheckUpdates();
        a.menuAbout();
        assertEquals(List.of("check", "about"), fake.calls);
    }

    private static final class FakeUpdater implements UpdateService {
        final List<String> calls = new ArrayList<>();

        @Override
        public void checkForUpdates(JFrame frame) {
            calls.add("check");
        }

        @Override
        public void showAbout(JFrame frame) {
            calls.add("about");
        }
    }

    @Test
    void gameOverLeaveDoesNotAsk() {
        newApp();
        GoPanel panel = startGo();
        clickPanel(panel, 610, 654);   // pass 按钮 -> AI 也 pass -> 终局
        assertTrue(panel.gameOver());
        panel.leaveToLobby();
        assertNull(askedPanel, "终局离场不该问保存");
        assertNull(app.currentPanel());
        assertNull(store.load("go"));
    }
}
