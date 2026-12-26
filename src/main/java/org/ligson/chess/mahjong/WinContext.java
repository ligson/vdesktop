package org.ligson.chess.mahjong;

import java.util.List;

/**
 * 计番输入：一家和牌瞬间的完整快照。FanScorer 只吃这个 + 拆法。
 *
 * concealed = 暗张计数（14 − 3×副露数，杠按一副露算，暗杠 4 张全在副露侧）；
 * winTile   = 和的那张（自摸张 / 点和张 / 被抢的张）。
 */
public record WinContext(
        int[] concealed,
        List<Meld> melds,
        int winTile,
        boolean selfDrawn,      // 自摸（含杠上；含妙手/海底语境）
        boolean robbedKong,     // 抢杠和
        boolean kongFlower,     // 杠上开花（杠后补牌自摸和）
        boolean firstDraw,      // 妙手回春：庄第 1 摸
        boolean seaBottom,      // 海底捞月：墙尾最后一张自摸和
        int seatWind,           // 门风 27..30
        int prevailingWind) {   // 圈风（v1 恒东 27）

    public static WinContext of(Hand concealed, List<Meld> melds, int winTile,
                                boolean selfDrawn, int seatWind) {
        return new WinContext(concealed.counts(), melds, winTile, selfDrawn,
                false, false, false, false, seatWind, Tile.WIND_E);
    }

    public WinContext withFlag(boolean robbedKong, boolean kongFlower,
                               boolean firstDraw, boolean seaBottom) {
        return new WinContext(concealed, melds, winTile, selfDrawn,
                robbedKong, kongFlower, firstDraw, seaBottom, seatWind, prevailingWind);
    }

    /** 全部 14 张（暗张 + 副露）的 tile id 是否满足谓词 —— 色番检测器共用。 */
    public boolean allTiles(java.util.function.IntPredicate pred) {
        for (int i = 0; i < Tile.KINDS; i++) {
            if (concealed[i] > 0 && !pred.test(i)) {
                return false;
            }
        }
        for (Meld m : melds) {
            if (!pred.test(m.tile())) {
                return false;
            }
        }
        return true;
    }

    /** 14 张里是否含某种牌。 */
    public boolean contains(int tile) {
        if (concealed[tile] > 0) {
            return true;
        }
        for (Meld m : melds) {
            if (m.tile() == tile) {
                return true;
            }
        }
        return false;
    }
}