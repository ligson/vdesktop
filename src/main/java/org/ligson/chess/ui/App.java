package org.ligson.chess.ui;

import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Game;
import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SavedSession;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.update.GitHubUpdateService;
import org.ligson.chess.update.UpdateService;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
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
    private final UpdateService updater;
    private final Map<String, GameHostPanel> panels = new LinkedHashMap<>();
    private final LobbyPanel lobby;
    private JFrame frame;   // 测试里可为 null
    private GameHostPanel current;

    public App(List<Game> games, Map<String, Profile> profiles, SessionStore store, SavePrompt savePrompt) {
        this(games, profiles, store, savePrompt, new GitHubUpdateService());
    }

    public App(List<Game> games, Map<String, Profile> profiles, SessionStore store,
               SavePrompt savePrompt, UpdateService updater) {
        super(new CardLayout());
        this.cards = (CardLayout) getLayout();
        this.store = store;
        this.savePrompt = savePrompt;
        this.updater = updater;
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
            case "mahjong" -> new MahjongPanel(this, store, profile);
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

    private boolean centered;

    private void repack() {
        if (frame != null) {
            frame.pack();
            if (!centered) {      // 只首次居中；之后窗口位置/大小归用户
                centered = true;
                frame.setLocationRelativeTo(null);
            }
        }
    }

    // ------------------------------------------------------------------
    // 菜单栏（Main 挂到 JFrame；菜单动作走下面这几个方法，测试可直接调）
    // ------------------------------------------------------------------

    /** 悔棋（F2 同效）。 */
    public void menuUndo() {
        if (current != null) {
            current.undo();
        }
    }

    /** 新开局 / 换难度：回到选难度覆盖层（F1 同效）。 */
    public void menuNewGame() {
        if (current != null) {
            current.backToChooser();
        }
    }

    /** 回大厅（F3 / 右上角按钮同效）。 */
    public void menuLeave() {
        if (current != null) {
            current.leaveToLobby();
        }
    }

    /** 难度菜单：立即以该难度重开一局。 */
    public void menuSetLevel(AiLevel newLevel) {
        if (current != null) {
            current.startGame(newLevel);
        }
    }

    /** 检查更新：查 GitHub 最新 release，有新版引导下载安装。 */
    public void menuCheckUpdates() {
        updater.checkForUpdates(frame);
    }

    /** 关于手谈：名称 / 版本 / 发布页。 */
    public void menuAbout() {
        updater.showAbout(frame);
    }

    public JMenuBar buildMenuBar() {
        JMenuItem undo = new JMenuItem("悔棋  (F2)");
        undo.addActionListener(e -> menuUndo());
        JMenuItem newGame = new JMenuItem("新开局 / 换难度  (F1)");
        newGame.addActionListener(e -> menuNewGame());
        JMenuItem leave = new JMenuItem("回大厅  (F3)");
        leave.addActionListener(e -> menuLeave());

        JMenu levels = new JMenu("难度");
        ButtonGroup group = new ButtonGroup();
        JRadioButtonMenuItem[] radios = new JRadioButtonMenuItem[AiLevel.values().length];
        for (int i = 0; i < radios.length; i++) {
            AiLevel l = AiLevel.values()[i];
            radios[i] = new JRadioButtonMenuItem(l.label());
            radios[i].addActionListener(e -> menuSetLevel(l));
            group.add(radios[i]);
            levels.add(radios[i]);
        }

        JMenu game = new JMenu("游戏");
        game.add(undo);
        game.add(newGame);
        game.addSeparator();
        game.add(leave);
        game.addSeparator();
        game.add(levels);

        // 菜单展开时（menuSelected）同步可用性（大厅里没对局）和当前难度勾选
        MenuListener sync = new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                GameHostPanel p = current;
                boolean inGame = p != null && p.currentLevel() != null;
                undo.setEnabled(inGame);
                newGame.setEnabled(inGame);
                leave.setEnabled(inGame);
                levels.setEnabled(inGame);
                if (inGame) {
                    radios[p.currentLevel().ordinal()].setSelected(true);
                }
            }

            @Override
            public void menuDeselected(MenuEvent e) {
            }

            @Override
            public void menuCanceled(MenuEvent e) {
            }
        };
        game.addMenuListener(sync);
        levels.addMenuListener(sync);

        JMenuItem checkUpdates = new JMenuItem("检查更新…");
        checkUpdates.addActionListener(e -> menuCheckUpdates());
        JMenuItem about = new JMenuItem("关于手谈");
        about.addActionListener(e -> menuAbout());
        JMenu help = new JMenu("帮助");
        help.add(checkUpdates);
        help.add(about);

        JMenu sound = new JMenu("声音");
        JCheckBoxMenuItem soundOn = new JCheckBoxMenuItem("音效", !SoundManager.isMuted());
        soundOn.addActionListener(e -> SoundManager.setMuted(!soundOn.isSelected()));
        JCheckBoxMenuItem musicOn = new JCheckBoxMenuItem("背景音", !SoundManager.isMusicMuted());
        musicOn.addActionListener(e -> {
            SoundManager.setMusicMuted(!musicOn.isSelected());
            if (musicOn.isSelected() && current != null) {
                SoundManager.startBackground(current.game().id());
            }
        });
        sound.add(soundOn);
        sound.add(musicOn);
        sound.addSeparator();
        JMenu backgroundStyles = new JMenu("背景风格");
        ButtonGroup backgroundGroup = new ButtonGroup();
        for (SoundManager.BackgroundStyle style : SoundManager.BackgroundStyle.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(style.label(),
                    SoundManager.backgroundStyle() == style && !SoundManager.isMusicMuted());
            item.addActionListener(e -> {
                if (style == SoundManager.BackgroundStyle.CUSTOM) {
                    SoundManager.setBackgroundStyle(style);
                } else {
                    SoundManager.setBackgroundStyle(style);
                }
                musicOn.setSelected(true);
                if (current != null) {
                    SoundManager.startBackground(current.game().id());
                }
            });
            backgroundGroup.add(item);
            backgroundStyles.add(item);
        }
        sound.add(backgroundStyles);

        JMenu speed = new JMenu("速度");
        ButtonGroup speedGroup = new ButtonGroup();
        double[] speeds = {1.0, 1.5, 2.0};
        for (double value : speeds) {
            String label = value == 1.0 ? "1×" : value == 1.5 ? "1.5×" : "2×";
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(label, value == 1.0);
            item.addActionListener(e -> {
                if (current != null) {
                    current.setPlaySpeed(value);
                }
            });
            speedGroup.add(item);
            speed.add(item);
        }

        JMenuBar bar = new JMenuBar();
        bar.add(game);
        bar.add(sound);
        bar.add(speed);
        bar.add(help);
        return bar;
    }
}
