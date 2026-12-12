package org.ligson.chess.update;

import org.junit.jupiter.api.Test;
import org.ligson.chess.update.ReleaseInfo.Asset;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GitHub Releases 响应解析 + 平台资产挑选（喂固定 JSON，不碰网络）。
 * fixture 按真实响应的形状缩样：多余字段（uploader、node_id、label…）都在，
 * 解析器只该挑自己认识的。
 */
class GitHubReleasesTest {

    /** 仿 releases/latest 的真实响应（资产名是 GitHub 落库后的 ASCII 剔名，见 doc/release.md）。 */
    private static final String LATEST = """
            {
              "url": "https://api.github.com/repos/ligson/vdesktop/releases/123",
              "tag_name": "v1.2.0",
              "name": "v1.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/ligson/vdesktop/releases/tag/v1.2.0",
              "assets": [
                {
                  "id": 1,
                  "node_id": "RA_x",
                  "name": "-1.2.0.dmg",
                  "label": "手谈-1.2.0.dmg",
                  "content_type": "application/octet-stream",
                  "size": 51380224,
                  "browser_download_url": "https://github.com/ligson/vdesktop/releases/download/v1.2.0/-1.2.0.dmg"
                },
                {
                  "id": 2,
                  "name": "-1.2.0.exe",
                  "label": "手谈-1.2.0.exe",
                  "size": 52903936,
                  "browser_download_url": "https://github.com/ligson/vdesktop/releases/download/v1.2.0/-1.2.0.exe"
                },
                {
                  "id": 3,
                  "name": "checksums.txt",
                  "size": 0,
                  "browser_download_url": "https://github.com/ligson/vdesktop/releases/download/v1.2.0/checksums.txt"
                }
              ]
            }
            """;

    @Test
    void parsesTagUrlAndAssets() {
        ReleaseInfo info = GitHubReleases.parse(LATEST);
        assertEquals("v1.2.0", info.tag());
        assertEquals("https://github.com/ligson/vdesktop/releases/tag/v1.2.0", info.htmlUrl());
        assertEquals(3, info.assets().size());
        Asset dmg = info.assets().get(0);
        assertEquals("-1.2.0.dmg", dmg.name());
        assertEquals(51380224L, dmg.size());
        assertTrue(dmg.url().endsWith("-1.2.0.dmg"));
    }

    @Test
    void assetMissingUrlIsSkipped() {
        ReleaseInfo info = GitHubReleases.parse("""
                {"tag_name": "v9.9.9", "html_url": "u",
                 "assets": [{"name": "no-url.txt", "size": 3},
                            {"name": "ok.exe", "browser_download_url": "http://x/ok.exe", "size": 9}]}
                """);
        assertEquals(1, info.assets().size());
        assertEquals("ok.exe", info.assets().get(0).name());
    }

    @Test
    void missingAssetsFieldYieldsEmptyList() {
        ReleaseInfo info = GitHubReleases.parse("{\"tag_name\": \"v1.0.0\"}");
        assertEquals("v1.0.0", info.tag());
        assertNull(info.htmlUrl());
        assertEquals(List.of(), info.assets());
    }

    @Test
    void pickAssetByOs() {
        ReleaseInfo info = GitHubReleases.parse(LATEST);
        Asset exe = GitHubReleases.pickAsset(info.assets(), "Windows 11");
        assertNotNull(exe);
        assertTrue(exe.name().endsWith(".exe"));

        Asset dmg = GitHubReleases.pickAsset(info.assets(), "Mac OS X");
        assertNotNull(dmg);
        assertTrue(dmg.name().endsWith(".dmg"));
    }

    @Test
    void pickAssetPrefersExeOverMsi() {
        List<Asset> assets = List.of(
                new Asset("-1.2.0.msi", "http://x/-1.2.0.msi", 1),
                new Asset("-1.2.0.exe", "http://x/-1.2.0.exe", 2));
        Asset a = GitHubReleases.pickAsset(assets, "Windows Server 2022");
        assertNotNull(a);
        assertTrue(a.name().endsWith(".exe"), "exe 应优先于 msi");
    }

    @Test
    void pickAssetNoMatch() {
        ReleaseInfo info = GitHubReleases.parse(LATEST);
        assertNull(GitHubReleases.pickAsset(info.assets(), "Linux"), "没打 Linux 包");
        assertNull(GitHubReleases.pickAsset(List.of(), "Windows 11"));
        assertNull(GitHubReleases.pickAsset(null, "Windows 11"));
    }
}