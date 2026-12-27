package org.ligson.chess.mahjong;

/** Named rule presets. More regional presets can be added without changing the engine contract. */
public enum MahjongRuleSet {
    LOCAL_PUSH_OVER("无吃无番推倒胡", 0, "不允许吃，也不计算番数。四组牌加一对将，或七小对即可胡。可以碰、明杠、暗杠和加杠，杠后从牌尾补牌。点炮由放炮者赔，自摸三家赔，一炮可以多家胡。"),
    FAN_3("三番起和", 3, "不允许吃。基础牌型成立并达到 3 番才可以胡，碰和各种杠都可以。"),
    FAN_5("五番起和", 5, "不允许吃。基础牌型成立并达到 5 番才可以胡，碰和各种杠都可以。"),
    FAN_8("八番起和", 8, "不允许吃。基础牌型成立并达到 8 番才可以胡，碰和各种杠都可以。");

    private final String label;
    private final int fanGate;
    private final String description;

    MahjongRuleSet(String label, int fanGate, String description) {
        this.label = label;
        this.fanGate = fanGate;
        this.description = description;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public int fanGate() { return fanGate; }

    public static MahjongRuleSet fromId(String id) {
        try { return valueOf(id); } catch (RuntimeException ignored) { return LOCAL_PUSH_OVER; }
    }
}
