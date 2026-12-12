package org.ligson.chess.update;

import java.util.List;

/**
 * GitHub Releases API `/releases/latest` 响应里我们关心的那一小块。
 *
 * @param tag     发布 tag（如 `v1.2.0`）
 * @param htmlUrl 发布页 URL
 * @param assets  附件列表
 */
public record ReleaseInfo(String tag, String htmlUrl, List<Asset> assets) {

    /**
     * 一个 release 附件。
     *
     * @param name 落库名。注意 GitHub 资产 name 只认 ASCII——中文品牌名会被剔掉
     *             （`手谈-1.2.0.dmg` 落库成 `-1.2.0.dmg`，见 doc/release.md），
     *             所以挑资产按**扩展名**匹配，别按名字前缀
     * @param url  browser_download_url（下载时会 302 到 CDN）
     * @param size 字节数（0 = 未知）
     */
    public record Asset(String name, String url, long size) {
    }
}