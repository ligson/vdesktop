package org.ligson.chess.mahjong;

/**
 * 副露（鸣牌）：碰 / 明杠 / 暗杠 / 加杠，牌面 tile + 谁家鸣的。
 * 拆牌枚举里的"面子"（顺/刻）用 {@link Decomposition.Set}，两者别混。
 */
public record Meld(Kind kind, int seat, int tile) {

    public enum Kind {
        PON,
        KONG_OPEN,
        KONG_CLOSED,
        KONG_ADDED
    }

    public boolean isKong() {
        return kind != Kind.PON;
    }

    public boolean isConcealed() {
        return kind == Kind.KONG_CLOSED;
    }

    public static Meld pon(int seat, int tile) {
        return new Meld(Kind.PON, seat, tile);
    }

    public static Meld openKong(int seat, int tile) {
        return new Meld(Kind.KONG_OPEN, seat, tile);
    }

    public static Meld closedKong(int seat, int tile) {
        return new Meld(Kind.KONG_CLOSED, seat, tile);
    }

    public static Meld addedKong(int seat, int tile) {
        return new Meld(Kind.KONG_ADDED, seat, tile);
    }
}