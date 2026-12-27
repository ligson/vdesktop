package org.ligson.chess.mahjong.fan;

import org.ligson.chess.mahjong.Decomposition;
import org.ligson.chess.mahjong.Decomposer;
import org.ligson.chess.mahjong.Hand;
import org.ligson.chess.mahjong.WinContext;
import org.ligson.chess.mahjong.WinResult;
import org.ligson.chess.mahjong.WinResult.FanHit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 计番：拆法 × 全表检测器 → 命中集合 → 按分降序做排除（传递闭包加载时算好）→
 * 取 (总番, 番数多, 表内序) 最优的拆法。
 *
 * 8 番门槛不在这里——入口（自摸/鸣牌/抢杠）拿 total 自己比。
 */
public final class FanScorer {

    private FanScorer() {
    }

    /** 计分（不判和；空拆法 = 没和，返回 empty）。 */
    public static WinResult score(WinContext ctx) {
        Hand hand = new Hand(ctx.concealed());
        List<Decomposition> decomps = new ArrayList<>();
        if (hand.isThirteenOrphans()) {
            decomps.add(Decomposition.virtualOrphans());
        }
        if (hand.isSevenPairs()) {
            decomps.add(Decomposition.virtualSevenPairs());
        } else {
            decomps.addAll(Decomposer.decompose(ctx.concealed()));
        }
        WinResult best = null;
        int bestCount = -1;
        for (Decomposition dec : decomps) {
            WinResult r = scoreDecomp(ctx, dec);
            if (r == null) {
                continue;
            }
            if (best == null || r.total() > best.total()
                    || (r.total() == best.total() && r.fans().size() > bestCount)) {
                best = r;
                bestCount = r.fans().size();
            }
        }
        return best == null ? WinResult.empty() : best;
    }

    /** Structural Hu check, independent of the MCR 8-fan gate. */
    public static boolean hasWinningShape(WinContext ctx) {
        Hand hand = new Hand(ctx.concealed());
        return hand.isThirteenOrphans() || hand.isSevenPairs()
                || !Decomposer.decompose(ctx.concealed()).isEmpty();
    }

    private static WinResult scoreDecomp(WinContext ctx, Decomposition dec) {
        List<Hit> hits = new ArrayList<>();
        for (FanRule rule : FanRules.ALL) {
            int c = rule.detect().count(ctx, dec);
            if (c > 0) {
                int pts = rule.perOccurrence() ? Math.min(c, rule.cap()) * rule.points() : rule.points();
                hits.add(new Hit(rule, pts));
            }
        }
        if (hits.isEmpty()) {
            return WinResult.empty();
        }
        // 排除：按 (分数降序, 表内序) 遍历，保留者移除其 implies 闭包
        hits.sort(Comparator.comparingInt((Hit h) -> h.pts).reversed()
                .thenComparingInt(h -> FanRules.index(h.rule.id())));
        Set<String> removed = new HashSet<>();
        List<FanHit> kept = new ArrayList<>();
        int total = 0;
        for (Hit h : hits) {
            if (removed.contains(h.rule.id())) {
                continue;
            }
            kept.add(new FanHit(h.rule.id(), h.rule.name(), h.pts));
            total += h.pts;
            for (String imp : FanRules.closureOf(h.rule.id())) {
                removed.add(imp);
            }
        }
        kept.sort(Comparator.comparingInt((FanHit f) -> f.points()).reversed());
        return new WinResult(List.copyOf(kept), total);
    }

    private record Hit(FanRule rule, int pts) {
    }
}
