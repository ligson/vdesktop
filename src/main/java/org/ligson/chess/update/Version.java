package org.ligson.chess.update;

/**
 * 版本号：解析 + 比较。tag 带不带 `v` 前缀都行（`v1.2.0` == `1.2.0`）。
 *
 * 来源：打包版读 jar manifest 的 `Implementation-Version`（pom 里
 * maven-jar-plugin 的 addDefaultImplementationEntries 写入）；
 * `java -cp target/classes` 开发模式没有 manifest，落到 `"dev"`——
 * dev 与任何数字版本比较都算"更新"，开发机不会被更新提示骚扰。
 */
public record Version(String raw) implements Comparable<Version> {

    public static Version current() {
        String v = Version.class.getPackage().getImplementationVersion();
        return of(v == null || v.isBlank() ? "dev" : v);
    }

    public static Version of(String s) {
        String t = s == null ? "" : s.strip();
        if (!t.isEmpty() && (t.charAt(0) == 'v' || t.charAt(0) == 'V')) {
            t = t.substring(1);
        }
        return new Version(t);
    }

    @Override
    public int compareTo(Version o) {
        String[] a = raw.split("\\.");
        String[] b = o.raw.split("\\.");
        int n = Math.min(a.length, b.length);
        for (int k = 0; k < n; k++) {
            int c = compareSegment(a[k], b[k]);
            if (c != 0) {
                return c;
            }
        }
        return Integer.compare(a.length, b.length);
    }

    /** 两段都是纯数字按数值比（1.10 > 1.9），否则按字符串比（dev > 1.2.0 同理）。 */
    private static int compareSegment(String x, String y) {
        if (isDigits(x) && isDigits(y)) {
            return Long.compare(Long.parseLong(x), Long.parseLong(y));
        }
        return x.compareTo(y);
    }

    private static boolean isDigits(String s) {
        return !s.isEmpty() && s.chars().allMatch(Character::isDigit);
    }
}