package org.ligson.chess.update;

import org.ligson.chess.update.ReleaseInfo.Asset;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * GitHub Releases 客户端：查本仓库（ligson/vdesktop）的最新 release。
 *
 * 未认证 API 限流 60 次/小时/IP，手动点"检查更新"远远够用。
 * JSON 用 {@link Json} 手解（零依赖原则不破例）。
 */
public final class GitHubReleases {

    public static final String REPO = "ligson/vdesktop";
    public static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";

    private static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";

    private GitHubReleases() {
    }

    /** 查最新 release（/latest 天然跳过 draft 和 pre-release）。 */
    public static ReleaseInfo fetchLatest() throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(API_LATEST))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "shoutan-updater")   // GitHub API 强制要求 UA
                .GET()
                .build();
        HttpResponse<String> resp = client.send(req,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("GitHub API 返回 HTTP " + resp.statusCode()
                    + (resp.statusCode() == 403 ? "（可能触发了限流）" : ""));
        }
        return parse(resp.body());
    }

    /** 从 JSON 文本里抠出 tag / 发布页 / 资产列表（单独抽出来好测，不碰网络）。 */
    static ReleaseInfo parse(String json) {
        Map<String, Object> root = Json.asObject(Json.parse(json));
        String tag = str(root, "tag_name");
        String htmlUrl = str(root, "html_url");
        List<Asset> assets = new ArrayList<>();
        if (root.get("assets") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> a = (Map<String, Object>) m;
                    String name = str(a, "name");
                    String url = str(a, "browser_download_url");
                    long size = a.get("size") instanceof Number n ? n.longValue() : 0;
                    if (name != null && url != null) {
                        assets.add(new Asset(name, url, size));
                    }
                }
            }
        }
        return new ReleaseInfo(tag, htmlUrl, List.copyOf(assets));
    }

    /** 本平台该下哪个附件：按扩展名挑（win: exe > msi；mac: dmg > pkg），没有就 null。 */
    static Asset pickAsset(List<Asset> assets, String osName) {
        String os = osName == null ? "" : osName.toLowerCase();
        String[] prefer;
        if (os.contains("win")) {
            prefer = new String[]{".exe", ".msi"};
        } else if (os.contains("mac") || os.contains("darwin")) {
            prefer = new String[]{".dmg", ".pkg"};
        } else {
            return null;
        }
        if (assets == null) {
            return null;
        }
        for (String ext : prefer) {
            for (Asset a : assets) {
                if (a.name().toLowerCase().endsWith(ext)) {
                    return a;
                }
            }
        }
        return null;
    }

    static Asset pickAssetForThisOs(List<Asset> assets) {
        return pickAsset(assets, System.getProperty("os.name"));
    }

    private static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof String s && !s.isBlank() ? s : null;
    }
}