package org.ligson.chess.update;

import org.ligson.chess.update.ReleaseInfo.Asset;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Image;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 检查更新 + 关于（菜单栏"帮助"）。
 *
 * 检查更新流程：
 *   菜单点击 -> 后台线程查 GitHub Releases latest（模态"正在检查…"垫底）
 *   -> 回 EDT 弹结果：
 *     · 请求失败      -> 报错 + [打开发布页]
 *     · 已是最新      -> 告知
 *     · 有新版        -> [下载并安装 | 打开发布页 | 取消]
 *   下载：进度对话框（可取消）-> 存到 <tmp>/shoutan-update/shoutan-<版本>.<扩展名>
 *   完事自动打开：Windows 直接起安装器（UAC 由 stub 自己弹）；
 *   mac `open` 挂载 dmg（Finder 弹拖拽安装窗）。
 *
 * 线程模型：网络/下载都在 worker 线程，一切弹窗走 EDT——
 * 模态对话框用 invokeLater 打开（modal 循环里照常派发后续事件），
 * worker 用 invokeAndWait 收口（dispose + 弹下一个）。
 */
public class GitHubUpdateService implements UpdateService {

    private static final String USER_AGENT = "shoutan-updater";

    /** 防连点：一次检查没跑完再点菜单不重复起线程。 */
    private final AtomicBoolean checking = new AtomicBoolean();

    // ------------------------------------------------------------------
    // 关于
    // ------------------------------------------------------------------

    @Override
    public void showAbout(JFrame frame) {
        Version current = Version.current();
        JLabel text = new JLabel(html("""
                <html>
                <h1 style="margin:0 0 2 0">手谈</h1>
                <p style="margin:0 0 12 0;color:#666">棋类对弈合集 · 五子棋 / 围棋 / 中国象棋</p>
                <p style="margin:0 0 4 0">版本 <b>%s</b></p>
                <p style="margin:0"><a href="%s">GitHub 发布页 ↗</a></p>
                </html>
                """.formatted(esc(current.raw()), GitHubReleases.RELEASES_PAGE)));

        JComponent message = text;
        Image icon = loadAppIcon();
        if (icon != null) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 4));
            row.add(new JLabel(new ImageIcon(icon.getScaledInstance(72, 72, Image.SCALE_SMOOTH))));
            row.add(text);
            message = row;
        }
        JOptionPane.showMessageDialog(frame, message, "关于手谈", JOptionPane.PLAIN_MESSAGE);
    }

    /** jar 内 512px 图标（与 Main 的 Dock 图标同源）；读不到就不显示，只影响观感。 */
    private static Image loadAppIcon() {
        try (InputStream in = GitHubUpdateService.class.getResourceAsStream("/assets/icon.png")) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception ignored) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 检查更新
    // ------------------------------------------------------------------

    @Override
    public void checkForUpdates(JFrame frame) {
        if (!checking.compareAndSet(false, true)) {
            return;
        }
        JDialog busy = busyDialog(frame, "正在检查更新…");
        SwingUtilities.invokeLater(() -> busy.setVisible(true));   // 模态，modal 循环里继续收事件

        Thread worker = new Thread(() -> {
            ReleaseInfo latest = null;
            String error = null;
            try {
                latest = GitHubReleases.fetchLatest();
            } catch (Exception ex) {
                error = describe(ex);
            }
            final ReleaseInfo info = latest;
            final String err = error;
            try {
                SwingUtilities.invokeAndWait(() -> {
                    busy.dispose();
                    report(frame, info, err);
                });
            } catch (Exception ignored) {
                // EDT 已在关机之类，放弃
            } finally {
                checking.set(false);
            }
        }, "update-check");
        worker.setDaemon(true);
        worker.start();
    }

    /** 检查结果三分支（EDT）。 */
    private void report(JFrame frame, ReleaseInfo latest, String error) {
        Version current = Version.current();
        try {
            if (error != null) {
                Object[] opts = {"打开发布页", "好"};
                int c = JOptionPane.showOptionDialog(frame,
                        html("检查更新失败：<br><code>" + esc(error)
                                + "</code><br><br>也可以手动打开 GitHub 发布页看看。"),
                        "检查更新", JOptionPane.DEFAULT_OPTION, JOptionPane.ERROR_MESSAGE,
                        null, opts, opts[0]);
                if (c == 0) {
                    openReleasesPage();
                }
                return;
            }

            Version newest = Version.of(latest.tag());
            if (newest.compareTo(current) <= 0) {
                JOptionPane.showMessageDialog(frame,
                        html("已是最新版本 <b>v" + esc(current.raw()) + "</b>。"),
                        "检查更新", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            Object[] opts = {"下载并安装", "打开发布页", "取消"};
            int c = JOptionPane.showOptionDialog(frame,
                    html("发现新版本 <b>v" + esc(newest.raw()) + "</b>（当前 v" + esc(current.raw())
                            + "）<br><br>去 GitHub 下载并安装？"),
                    "检查更新", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                    null, opts, opts[0]);
            if (c == 0) {
                download(frame, latest, newest);
            } else if (c == 1) {
                openReleasesPage();
            }
        } finally {
            checking.set(false);
        }
    }

    // ------------------------------------------------------------------
    // 下载 + 起安装器
    // ------------------------------------------------------------------

    private void download(JFrame frame, ReleaseInfo info, Version latest) {
        Asset asset = GitHubReleases.pickAssetForThisOs(info.assets());
        if (asset == null) {
            Object[] opts = {"打开发布页", "好"};
            int c = JOptionPane.showOptionDialog(frame,
                    html("发布 <b>v" + esc(latest.raw()) + "</b> 里没找到本平台的安装包"
                            + "（" + esc(System.getProperty("os.name")) + "）。"),
                    "检查更新", JOptionPane.DEFAULT_OPTION, JOptionPane.ERROR_MESSAGE,
                    null, opts, opts[0]);
            if (c == 0) {
                openReleasesPage();
            }
            return;
        }

        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "shoutan-update");
        Path dest;
        try {
            Files.createDirectories(dir);
            dest = dir.resolve("shoutan-" + latest.raw() + extOf(asset.name()));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(frame,
                    html("下载目录建不出来：<br><code>" + esc(dir.toString()) + "</code>"),
                    "检查更新", JOptionPane.ERROR_MESSAGE);
            return;
        }

        AtomicBoolean cancel = new AtomicBoolean();
        JProgressBar bar = new JProgressBar(0, 100);
        JLabel status = new JLabel(asset.size() > 0
                ? "正在下载…（约 " + mb(asset.size()) + "）"
                : "正在下载…");
        JDialog dlg = new JDialog(frame, "下载更新 v" + latest.raw(), true);
        JButton cancelBtn = new JButton("取消");
        cancelBtn.addActionListener(e -> cancel.set(true));
        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
        content.add(status, BorderLayout.NORTH);
        content.add(bar, BorderLayout.CENTER);
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        south.add(cancelBtn);
        content.add(south, BorderLayout.SOUTH);
        dlg.setContentPane(content);
        dlg.setResizable(false);
        dlg.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dlg.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                cancel.set(true);       // 点 X 等于取消
            }
        });
        dlg.pack();
        dlg.setLocationRelativeTo(frame);
        SwingUtilities.invokeLater(() -> dlg.setVisible(true));

        final Asset a = asset;
        final Path target = dest;
        Thread worker = new Thread(() -> {
            boolean cancelled = false;
            String error = null;
            try {
                cancelled = downloadFile(a, target, bar, status, cancel);
            } catch (Exception ex) {
                error = "下载失败：" + describe(ex);
            }
            final boolean wasCancelled = cancelled;
            final String err = error;
            try {
                SwingUtilities.invokeAndWait(() -> {
                    dlg.dispose();
                    if (err != null) {
                        showError(frame, err);
                    } else if (!wasCancelled) {
                        afterDownload(frame, target, latest);
                    }
                });
            } catch (Exception ignored) {
            }
        }, "update-download");
        worker.setDaemon(true);
        worker.start();
    }

    /** 真下载。返回 true = 用户取消（半成品删掉）。进度按百分比节流刷 UI。 */
    private boolean downloadFile(Asset asset, Path dest, JProgressBar bar, JLabel status,
                                 AtomicBoolean cancel) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)     // browser_download_url 会 302 到 CDN
                .build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(asset.url()))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        HttpResponse<InputStream> resp = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() / 100 != 2) {
            throw new IOException("下载返回 HTTP " + resp.statusCode());
        }

        long total = asset.size();
        long done = 0;
        int lastPct = -1;
        byte[] buf = new byte[1 << 16];
        try (InputStream in = resp.body();
             OutputStream out = Files.newOutputStream(dest,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            while (true) {
                if (cancel.get()) {
                    Files.deleteIfExists(dest);
                    return true;
                }
                int n = in.read(buf);
                if (n < 0) {
                    break;
                }
                out.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    int pct = (int) Math.min(100, done * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        long fd = done;
                        int fp = pct;
                        SwingUtilities.invokeLater(() -> {
                            bar.setValue(fp);
                            status.setText("已下载 " + mb(fd) + " / " + mb(total)
                                    + "（" + fp + "%）");
                        });
                    }
                }
            }
        }
        return false;
    }

    /** 下载完成（EDT）：起安装器 / 挂载 dmg，再告知去处。 */
    private void afterDownload(JFrame frame, Path dest, Version latest) {
        String hint;
        try {
            if (isWindows()) {
                new ProcessBuilder(dest.toString()).start();     // UAC 由安装器 stub 自己弹
                hint = "安装器已启动，按向导走即可；"
                        + "若提示文件被占用，先关掉手谈再重试。";
            } else {
                new ProcessBuilder("open", dest.toString()).start();   // 挂载 dmg
                hint = "安装盘已挂载：把「手谈」拖进 Applications 覆盖旧版，然后推出安装盘。";
            }
        } catch (IOException e) {
            hint = "安装器没拉起来（" + esc(describe(e)) + "），手动双击下载的文件即可。";
        }
        Object[] opts = {"打开所在文件夹", "好"};
        int c = JOptionPane.showOptionDialog(frame,
                html("下载完成！已保存：<br><code>" + esc(dest.toString()) + "</code><br><br>" + hint),
                "更新下载完成", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, opts, opts[0]);
        if (c == 0) {
            try {
                Desktop.getDesktop().open(dest.getParent().toFile());
            } catch (Exception ignored) {
                // 无桌面环境就算了
            }
        }
    }

    private void showError(JFrame frame, String msg) {
        JOptionPane.showMessageDialog(frame, html(msg), "检查更新", JOptionPane.ERROR_MESSAGE);
    }

    private void openReleasesPage() {
        try {
            Desktop.getDesktop().browse(URI.create(GitHubReleases.RELEASES_PAGE));
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------

    private static JDialog busyDialog(JFrame frame, String title) {
        JDialog d = new JDialog(frame, title, true);
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(16, 20, 14, 20));
        p.add(new JProgressBar(), BorderLayout.CENTER);
        d.setContentPane(p);
        d.setResizable(false);
        d.pack();
        d.setLocationRelativeTo(frame);
        return d;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : ".bin";
    }

    private static String mb(long bytes) {
        return String.format("%.1f MB", bytes / 1024.0 / 1024.0);
    }

    private static String describe(Exception ex) {
        String m = ex.getMessage();
        return m == null || m.isBlank() ? ex.toString() : m;
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String html(String body) {
        return "<html>" + body + "</html>";
    }
}