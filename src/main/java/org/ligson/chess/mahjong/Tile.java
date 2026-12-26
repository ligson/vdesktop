package org.ligson.chess.mahjong;

/**
 * 牌编码：34 种 int —— 0..8 万1-9, 9..17 筒1-9, 18..26 索1-9,
 * 27..30 東南西北, 31 中, 32 發, 33 白。
 *
 * token 与绘制共用一套字母：1m..9m / 1p..9p / 1s..9s / E S W N / Z F B。
 * 计番引擎、AI、Hand 全部只吃 int[34]，Tile 只做编码 <-> 可读形式的翻译。
 */
public record Tile(int id) {

    public static final int KINDS = 34;
    public static final int WIND_E = 27;
    public static final int WIND_S = 28;
    public static final int WIND_W = 29;
    public static final int WIND_N = 30;
    public static final int DRAGON_Z = 31;
    public static final int DRAGON_F = 32;
    public static final int DRAGON_B = 33;

    /** 幺九牌集合（国士无双）：1/9 数牌 + 七种字牌。 */
    public static final int[] TERMINALS = {0, 8, 9, 17, 18, 26, 27, 28, 29, 30, 31, 32, 33};

    public enum Suit { M, P, S, HONOR }

    private static final Tile[] ALL = new Tile[KINDS];

    private static final String[] TOKENS = buildTokens();

    static {
        for (int i = 0; i < KINDS; i++) {
            ALL[i] = new Tile(i);
        }
    }

    private static String[] buildTokens() {
        String[] t = new String[KINDS];
        for (int i = 0; i < 27; i++) {
            t[i] = (i % 9 + 1) + String.valueOf("mps".charAt(i / 9));
        }
        String[] honors = {"E", "S", "W", "N", "Z", "F", "B"};
        for (int i = 0; i < honors.length; i++) {
            t[27 + i] = honors[i];
        }
        return t;
    }

    public static Tile of(int id) {
        return ALL[id];
    }

    public static Tile m(int rank) {
        return of(rank - 1);
    }

    public static Tile p(int rank) {
        return of(9 + rank - 1);
    }

    public static Tile s(int rank) {
        return of(18 + rank - 1);
    }

    public Suit suit() {
        return id >= 27 ? Suit.HONOR : Suit.values()[id / 9];
    }

    /** 数牌秩 1..9；字牌返回 -1（范围比较方便）。 */
    public int rank() {
        return id >= 27 ? -1 : id % 9 + 1;
    }

    public boolean isNumber() {
        return id < 27;
    }

    public boolean isWind() {
        return id >= WIND_E && id <= WIND_N;
    }

    public boolean isDragon() {
        return id >= DRAGON_Z;
    }

    public boolean isHonor() {
        return id >= 27;
    }

    /** 幺九牌：1/9 数牌或字牌。 */
    public boolean isTerminalOrHonor() {
        return isHonor() || rank() == 1 || rank() == 9;
    }

    public String token() {
        return TOKENS[id];
    }

    public static Tile parse(String token) {
        return of(parseId(token));
    }

    public static int parseId(String token) {
        if (token.length() == 2) {
            char c = token.charAt(1);
            int suit = switch (c) {
                case 'm' -> 0;
                case 'p' -> 9;
                case 's' -> 18;
                default -> -1;
            };
            if (suit >= 0) {
                int r = token.charAt(0) - '1';
                if (r >= 0 && r < 9) {
                    return suit + r;
                }
            }
            throw new IllegalArgumentException("牌 token: " + token);
        }
        int honor = switch (token) {
            case "E" -> WIND_E;
            case "S" -> WIND_S;
            case "W" -> WIND_W;
            case "N" -> WIND_N;
            case "Z" -> DRAGON_Z;
            case "F" -> DRAGON_F;
            case "B" -> DRAGON_B;
            default -> -1;
        };
        if (honor < 0) {
            throw new IllegalArgumentException("牌 token: " + token);
        }
        return honor;
    }
}