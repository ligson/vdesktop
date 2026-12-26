package org.ligson.chess.mahjong.fan;

import org.ligson.chess.mahjong.Decomposition;
import org.ligson.chess.mahjong.WinContext;

/**
 * 一条番种规则：检测器返回命中次数（0 = 未命中）。
 * 大多数番恒为 0/1；按次计的番（箭刻/暗杠/幺九刻/一般高/喜相逢/连六/四归一/双同刻）
 * 返回实际次数，points 为每次的番数，cap 封顶。
 */
public record FanRule(String id, String name, int points, boolean perOccurrence,
                      int cap, Detector detect) {

    public interface Detector {
        int count(WinContext ctx, Decomposition dec);
    }

    public static FanRule once(String id, String name, int points, Detector detect) {
        return new FanRule(id, name, points, false, 1, detect);
    }

    public static FanRule each(String id, String name, int points, int cap, Detector detect) {
        return new FanRule(id, name, points, true, cap, detect);
    }
}