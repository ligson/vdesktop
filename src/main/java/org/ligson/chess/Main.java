package org.ligson.chess;

import org.ligson.chess.core.Profile;
import org.ligson.chess.core.SessionStore;
import org.ligson.chess.go.GoGame;
import org.ligson.chess.gomoku.GomokuGame;
import org.ligson.chess.mahjong.MahjongGame;
import org.ligson.chess.ui.App;
import org.ligson.chess.xiangqi.XiangqiGame;
import org.ligson.chess.ui.JOptionPaneSavePrompt;

import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.Image;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 手谈（棋类对弈合集）入口：大厅选棋种（五子棋 15 路 / 围棋 19 路 / 中国象棋），
 * 对局中可随时回大厅换棋种，离开时询问是否保存进度。
 *
 * 数据目录 ~/.shoutan/：
 * - gomoku-profile.properties  五子棋 AI 画像（老档案 ~/.gomoku 自动迁移）
 * - go-profile.properties      围棋 AI 画像
 * - xiangqi-profile.properties 中国象棋 AI 画像
 * - sessions/                  各棋种的进度存档
 *
 * 运行: mvn compile exec:java  或  java -cp target/classes org.ligson.chess.Main
 * 操作: 鼠标落子 | F1 换难度 | F2 悔棋 | F3/右上角 回大厅 | R 再来一局 | P 停一手(围棋)
 * 窗口可任意拉大缩小，棋盘等比缩放铺满；"游戏"菜单 = 悔棋/新开局/回大厅/难度，
 * "帮助"菜单 = 检查更新（去 GitHub 下载安装）/关于。
 */
public class Main {

    /** jar 内 512px 图标（icns 同图转的 PNG）；读不到就返回 null，只影响开发模式 Dock 图标。 */
    private static Image loadIcon() {
        try (InputStream in = Main.class.getResourceAsStream("/assets/icon.png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Path home = Path.of(System.getProperty("user.home"), ".shoutan");
            SessionStore store = new SessionStore(home.resolve("sessions"));
            Map<String, Profile> profiles = new LinkedHashMap<>();
            profiles.put("gomoku", new Profile());   // 含 ~/.gomoku 老档案迁移
            profiles.put("go", new Profile(home.resolve("go-profile.properties")));
            profiles.put("xiangqi", new Profile(home.resolve("xiangqi-profile.properties")));
            profiles.put("mahjong", new Profile(home.resolve("mahjong-profile.properties")));

            App app = new App(List.of(new GomokuGame(), new GoGame(), new XiangqiGame(),
                            new MahjongGame()),
                    profiles, store, new JOptionPaneSavePrompt());

            JFrame frame = new JFrame("手谈 - 棋类对弈合集");
            frame.setContentPane(app);
            frame.setJMenuBar(app.buildMenuBar());
            frame.setResizable(true);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            // 打包版靠 bundle 的 icns；java -cp 开发模式靠这行，Dock 才不会挂 java 的杯子
            Image icon = loadIcon();
            if (icon != null) {
                frame.setIconImage(icon);
            }
            app.attach(frame);
            app.toLobby();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            app.lobby().requestFocusInWindow();
        });
    }
}