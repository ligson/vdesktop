package org.ligson.chess.mahjong;

import java.util.List;

/**
 * 计番结果：命中的番种（按分数降序）+ 总番。
 * 结算算分（§7）由引擎/面板拿 total 去分。
 */
public record WinResult(List<FanHit> fans, int total) {

    public record FanHit(String id, String name, int points) {
    }

    public static WinResult empty() {
        return new WinResult(List.of(), 0);
    }

    /**
     * 和牌分收支（杠分另由引擎累计）：荒牌 winner=-1。
     * 自摸：三家各付 F−8；点和：放炮家付 F、另两家各付 F−8。
     */
    public static int[] payoffs(int winner, int total, boolean tsumo, int discarder) {
        int[] pay = new int[4];
        if (winner < 0) {
            return pay;
        }
        int f = Math.max(total, 8);   // 门槛复核兜底
        for (int s = 0; s < 4; s++) {
            if (s == winner) {
                continue;
            }
            pay[s] = -(f - 8);
        }
        if (tsumo) {
            pay[winner] = 3 * (f - 8);
        } else {
            pay[discarder] -= 8;      // 放炮家补到全额 F
            pay[winner] = 3 * (f - 8) + 8;
        }
        return pay;
    }
}