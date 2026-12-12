package org.ligson.chess.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 版本号解析 + 比较：v 前缀、数值段、dev 兜底。 */
class VersionTest {

    @Test
    void ofStripsLeadingV() {
        assertEquals("1.2.0", Version.of("v1.2.0").raw());
        assertEquals("1.2.0", Version.of("V1.2.0").raw());
        assertEquals("1.2.0", Version.of("  1.2.0 ").raw());
        assertEquals("1.2.0", Version.of("v1.2.0").compareTo(Version.of("1.2.0")) == 0
                ? "1.2.0" : "?", "v 前缀不该影响比较");
    }

    @Test
    void currentReadsManifestOrFallsBackToDev() {
        // 测试跑在 target/classes 上：没有 manifest，应落到 dev
        Version v = Version.current();
        assertNotNull(v);
        assertEquals("dev", v.raw(), "开发/测试模式没有 manifest，版本应兜底为 dev");
    }

    @Test
    void numericSegmentsCompareAsNumbers() {
        assertTrue(Version.of("1.0.9").compareTo(Version.of("1.0.10")) < 0,
                "1.0.10 应大于 1.0.9（按数值不按字典序）");
        assertTrue(Version.of("1.10.0").compareTo(Version.of("1.9.0")) > 0);
        assertTrue(Version.of("2.0.0").compareTo(Version.of("1.99.99")) > 0);
        assertEquals(0, Version.of("1.2.0").compareTo(Version.of("1.2.0")));
    }

    @Test
    void shorterPrefixIsSmaller() {
        assertTrue(Version.of("1.1").compareTo(Version.of("1.1.0")) < 0);
        assertTrue(Version.of("1.2.0").compareTo(Version.of("1.2")) > 0);
        assertTrue(Version.of("1.1.0").compareTo(Version.of("1.2")) < 0,
                "1.2 即 1.2.0，第二段 1 < 2");
    }

    @Test
    void devCountsAsNewerThanAnyRelease() {
        // 开发模式跑源码：别被更新提示骚扰（dev 与数字段按字符串比，'d' > '1'）
        assertTrue(Version.of("dev").compareTo(Version.of("1.2.0")) > 0);
        assertTrue(Version.of("dev").compareTo(Version.of("99.0.0")) > 0);
    }
}