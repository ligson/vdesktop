package org.ligson.chess.update;

import javax.swing.JFrame;

/**
 * 菜单栏"帮助"的两件事：检查更新 / 关于。
 * 抽成接口是为了 {@code AppTest} 能注入假的（不真打 GitHub）。
 */
public interface UpdateService {

    /** 查 GitHub 最新 release，有新版就引导下载（后台线程 + 弹窗，frame 可为 null）。 */
    void checkForUpdates(JFrame frame);

    /** 弹"关于手谈"。 */
    void showAbout(JFrame frame);
}