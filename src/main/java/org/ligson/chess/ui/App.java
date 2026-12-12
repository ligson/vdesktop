package org.ligson.chess.ui;

import org.ligson.chess.core.Game;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;

import javax.swing.JFrame;
import javax.swing.JPanel;
import java.awt.CardLayout;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 应用壳：大厅 <-> 棋种面板 的 CardLayout 路由 + 对局中途离场的保存询问。
 *
 * 每种棋一个常驻面板实例（切回来进度还在内存里，磁盘存档只是跨会话保险）。
 * 加新棋 = 实现一个 {@code Game} + 一个 {@code GameHostPanel} 子类 + 在 {@link #panelFor} 挂上。
 */
public class App extends JPanel {

    private static final String LOBBY = "lobby";

    private final CardLayout cards;
    private final SessionStore store;
    private final SavePrompt savePrompt;
    private final Map<String, GameHostPanel> panels = new LinkedHashMap<>();
    private final LobbyPanel lobby;
    private JFrame frame;   // 测试里可为 null
    private GameHostPanel current;

    public App(List<Game> games, Map<String, Profile> profiles, SessionStore store, SavePrompt savePrompt) {
        super(new CardLayout());
        this.cards = (CardLayout) getLayout();
        this.store = store;
        this.savePrompt = savePrompt;
        for (Game g : games) {
            Profile profile = profiles.get(g.id());
            if (profile == null) {
                throw new IllegalArgumentException("棋种没有画像档案: " + g.id());
            }
            panels.put(g.id(), panelFor(g, profile));
        }
        lobby = new LobbyPanel(this, games, profiles, store);
        add(lobby, LOBBY);
        panels.forEach((id, panel) -> add(panel, id));
        cards.show(this, LOBBY);
    }

    /** id -> 面板类。加新棋在这里挂一行。（构造期内 this 逸出没问题：面板只存引用。） */
    private GameHostPanel panelFor(Game game, Profile profile) {
        return switch (game.id()) {
            case "gomoku" -> new GomokuPanel(this, store, profile);
            case "go" -> new GoPanel(this, store, profile);
            case "xiangqi" -> new XiangqiPanel(this, store, profile);
            default -> throw new IllegalArgumentException("没有 UI 面板的棋种: " + game.id());
        };
    }

    // ------------------------------------------------------------------
    // 路由
    // ------------------------------------------------------------------

    /** 进一种棋：有可恢复的存档就续玩，否则选难度开局。 */
    public void enterGame(String gameId, SavedSession session) {
        GameHostPanel panel = panels.get(gameId);
        if (panel == null) {
            return;
        }
        current = panel;
        panel.enterGame(session);
        cards.show(this, gameId);
        lobby.refresh();
        repack();
    }

    public void toLobby() {
        current = null;
        lobby.refresh();
        cards.show(this, LOBBY);
        repack();
    }

    /** 面板离场时的保存询问（默认 JOptionPane 三选项）。 */
    SavePrompt.Choice askLeave(GameHostPanel panel) {
        return savePrompt.ask(panel);
    }

    public GameHostPanel currentPanel() {
        return current;
    }

    public LobbyPanel lobby() {
        return lobby;
    }

    public SessionStore store() {
        return store;
    }

    public void attach(JFrame frame) {
        this.frame = frame;
        repack();
    }

    private void repack() {
        if (frame != null) {
            frame.pack();
            frame.setLocationRelativeTo(null);
        }
    }
}