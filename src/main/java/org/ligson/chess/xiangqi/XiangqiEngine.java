package org.ligson.chess.xiangqi;

import org.ligson.chess.core.GameEngine;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.List;

/**
 * 中国象棋规则引擎：9 列 10 行，红先行。
 *
 * 颜色映射到通用的 {@link StoneColor}：红 = BLACK（先行 = 人类），黑 = WHITE（电脑），
 * 面板负责把"黑/白"叫成"红/黑"。
 *
 * 走法全规则：马腿、象眼+不过河、士帅走九宫、炮隔子吃、兵过河横走、
 * 将帅照面（飞将）；将死与困毙都算输（走投无路 = 轮到的一方败）。
 *
 * AI 只有一手棋的 Stone（color/row/col 三格）可用，于是把"从哪走到哪"编码进去：
 * {@code Stone(null, fr*10+tr, fc*10+tc)}，{@link #encode}/{@link #decode} 负责往返。
 */
public class XiangqiEngine implements GameEngine {

    public static final int ROWS = 10;
    public static final int COLS = 9;

    /** 红方先行，映射 BLACK（人类）；黑方映射 WHITE（电脑）。 */
    public static final StoneColor RED = StoneColor.BLACK;
    public static final StoneColor BLACKSIDE = StoneColor.WHITE;

    public enum Kind { ROOK, KNIGHT, BISHOP, ADVISOR, KING, CANNON, PAWN }

    /** 棋子 = 颜色 + 种类（车马相仕帅炮兵 / 車馬象士將炮卒）。 */
    public record Piece(StoneColor color, Kind kind) {
    }

    /** 完整一手（带被吃子，供悔棋复原）。 */
    public record Move(Piece piece, int fr, int fc, int tr, int tc, Piece captured) {
        public XMove xmove() {
            return new XMove(fr, fc, tr, tc);
        }
    }

    /** AI/面板用的裸走法（起点行从 0 数，行在上）。 */
    public record XMove(int fr, int fc, int tr, int tc) {
    }

    private static final String[] BACK_RANK =
            {"ROOK", "KNIGHT", "BISHOP", "ADVISOR", "KING", "ADVISOR", "BISHOP", "KNIGHT", "ROOK"};

    private final Piece[][] grid = new Piece[ROWS][COLS];
    private final List<Move> moves = new ArrayList<>();
    private final List<Piece> captured = new ArrayList<>();
    private StoneColor turn = RED;

    public XiangqiEngine() {
        setup();
    }

    /** 标准开局摆法。 */
    private void setup() {
        for (int c = 0; c < COLS; c++) {
            grid[0][c] = new Piece(BLACKSIDE, Kind.valueOf(BACK_RANK[c]));
            grid[9][c] = new Piece(RED, Kind.valueOf(BACK_RANK[c]));
        }
        grid[2][1] = new Piece(BLACKSIDE, Kind.CANNON);
        grid[2][7] = new Piece(BLACKSIDE, Kind.CANNON);
        grid[7][1] = new Piece(RED, Kind.CANNON);
        grid[7][7] = new Piece(RED, Kind.CANNON);
        for (int c = 0; c < COLS; c += 2) {
            grid[3][c] = new Piece(BLACKSIDE, Kind.PAWN);
            grid[6][c] = new Piece(RED, Kind.PAWN);
        }
    }

    // ------------------------------------------------------------------
    // Stone 编解码（AI 只回得了一个 Stone）
    // ------------------------------------------------------------------

    public static Stone encode(XMove m) {
        return new Stone(null, m.fr() * 10 + m.tr(), m.fc() * 10 + m.tc());
    }

    public static XMove decode(Stone s) {
        return new XMove(s.row() / 10, s.col() / 10, s.row() % 10, s.col() % 10);
    }

    // ------------------------------------------------------------------
    // GameEngine
    // ------------------------------------------------------------------

    @Override
    public int size() {
        return ROWS;
    }

    @Override
    public boolean inBounds(int row, int col) {
        return row >= 0 && row < ROWS && col >= 0 && col < COLS;
    }

    public Piece pieceAt(int row, int col) {
        return inBounds(row, col) ? grid[row][col] : null;
    }

    @Override
    public StoneColor stoneAt(int row, int col) {
        Piece p = pieceAt(row, col);
        return p == null ? null : p.color();
    }

    @Override
    public boolean isEmpty(int row, int col) {
        return pieceAt(row, col) == null;
    }

    @Override
    public StoneColor currentTurn() {
        return turn;
    }

    @Override
    public int moveCount() {
        return moves.size();
    }

    /** 将死或困毙：轮到的这边没有任何合法着法就输了。 */
    @Override
    public boolean isOver() {
        return legalMoves(turn).isEmpty();
    }

    /** 终局赢家 = 轮到一方的对方（将死/困毙的都是走投无路方）。 */
    public StoneColor winner() {
        return turn.opposite();
    }

    @Override
    public void undoStep() {
        Move m = moves.remove(moves.size() - 1);
        grid[m.fr()][m.fc()] = m.piece();
        grid[m.tr()][m.tc()] = m.captured();
        if (m.captured() != null) {
            captured.remove(captured.size() - 1);
        }
        turn = m.piece().color();
    }

    @Override
    public List<String> historyTokens() {
        List<String> tokens = new ArrayList<>();
        for (Move m : moves) {
            tokens.add(m.fr() + "." + m.fc() + "." + m.tr() + "." + m.tc());
        }
        return tokens;
    }

    @Override
    public void restore(List<String> tokens) {
        setup();   // 棋谱只记坐标，棋子从标准摆法重演出来
        moves.clear();
        captured.clear();
        turn = RED;
        for (String t : tokens) {
            String[] p = t.split("\\.");
            move(Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        }
    }

    // ------------------------------------------------------------------
    // 走子 / 摆子 / 查询
    // ------------------------------------------------------------------

    public List<Move> moves() {
        return List.copyOf(moves);
    }

    public Move firstMove() {
        return moves.isEmpty() ? null : moves.get(0);
    }

    public Move lastMove() {
        return moves.isEmpty() ? null : moves.get(moves.size() - 1);
    }

    /** 该方被吃掉的子数（面板状态条用）。 */
    public int prisoners(StoneColor color) {
        int n = 0;
        for (Piece p : captured) {
            if (p.color() == color) {
                n++;
            }
        }
        return n;
    }

    /** 走一步（调用方保证该着法在这块棋盘上成立）。返回带被吃子的完整记录。 */
    public Move move(int fr, int fc, int tr, int tc) {
        Piece piece = grid[fr][fc];
        Piece take = grid[tr][tc];
        grid[tr][tc] = piece;
        grid[fr][fc] = null;   // 起点腾空；被吃子只进棋谱（悔棋时还原），不留"影子"
        Move m = new Move(piece, fr, fc, tr, tc, take);
        moves.add(m);
        if (take != null) {
            captured.add(take);
        }
        turn = turn.opposite();
        return m;
    }

    public Move move(XMove m) {
        return move(m.fr(), m.fc(), m.tr(), m.tc());
    }

    public Move move(Move m) {
        return move(m.fr(), m.fc(), m.tr(), m.tc());
    }

    /** 测试/摆局用：直接放一枚棋子（不进棋谱）。 */
    public void place(Piece piece, int row, int col) {
        grid[row][col] = piece;
    }

    /** 清空棋盘（测试/恢复用；开局摆法走构造器）。 */
    public void clear() {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                grid[r][c] = null;
            }
        }
    }

    /** 轮到一方的全部合法着法（伪合法 + 送将过滤）。 */
    public List<Move> legalMoves(StoneColor color) {
        List<Move> out = new ArrayList<>();
        for (Move m : pseudoMoves(color)) {
            Piece take = grid[m.tr()][m.tc()];
            grid[m.tr()][m.tc()] = m.piece();
            grid[m.fr()][m.fc()] = null;
            if (!inCheck(color)) {
                out.add(m);
            }
            grid[m.fr()][m.fc()] = m.piece();
            grid[m.tr()][m.tc()] = take;
        }
        return out;
    }

    /** 全部伪合法着法（不过滤送将；搜索内部/生成用）。 */
    private List<Move> pseudoMoves(StoneColor color) {
        List<Move> out = new ArrayList<>();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece p = grid[r][c];
                if (p != null && p.color() == color) {
                    genFrom(p, r, c, out);
                }
            }
        }
        return out;
    }

    /** 某一格的伪合法目标着法（面板高亮/AI 排序用）。 */
    public List<Move> movesFrom(int row, int col) {
        List<Move> out = new ArrayList<>();
        Piece p = pieceAt(row, col);
        if (p != null) {
            genFrom(p, row, col, out);
        }
        return out;
    }

    private void genFrom(Piece p, int r, int c, List<Move> out) {
        int fwd = p.color() == RED ? -1 : 1;
        switch (p.kind()) {
            case ROOK -> {
                for (int[] d : DIRS4) {
                    slide(p, r, c, d[0], d[1], out);
                }
            }
            case CANNON -> {
                for (int[] d : DIRS4) {
                    // 炮走直线不吃；隔一子吃
                    int rr = r + d[0];
                    int cc = c + d[1];
                    boolean screened = false;
                    while (inBounds(rr, cc)) {
                        Piece t = grid[rr][cc];
                        if (t == null) {
                            if (!screened) {
                                out.add(new Move(p, r, c, rr, cc, null));
                            }
                        } else if (!screened) {
                            screened = true;
                        } else {
                            out.add(new Move(p, r, c, rr, cc, t));
                            break;
                        }
                        rr += d[0];
                        cc += d[1];
                    }
                }
            }
            case KNIGHT -> {
                int[][] jumps = {{-2, -1}, {-2, 1}, {2, -1}, {2, 1}, {-1, -2}, {1, -2}, {-1, 2}, {1, 2}};
                for (int[] j : jumps) {
                    int rr = r + j[0];
                    int cc = c + j[1];
                    if (!inBounds(rr, cc) || ownAt(rr, cc, p.color())) {
                        continue;
                    }
                    // 马腿：两格方向的中点
                    int legR = Math.abs(j[0]) == 2 ? r + j[0] / 2 : r;
                    int legC = Math.abs(j[1]) == 2 ? c + j[1] / 2 : c;
                    if (grid[legR][legC] == null) {
                        out.add(new Move(p, r, c, rr, cc, grid[rr][cc]));
                    }
                }
            }
            case BISHOP -> {
                int[][] diags = {{-2, -2}, {-2, 2}, {2, -2}, {2, 2}};
                for (int[] d : diags) {
                    int rr = r + d[0];
                    int cc = c + d[1];
                    if (!inBounds(rr, cc) || ownAt(rr, cc, p.color())) {
                        continue;
                    }
                    if (!ownHalf(p.color(), rr)) {
                        continue;   // 象不过河
                    }
                    if (grid[r + d[0] / 2][c + d[1] / 2] == null) {   // 塞象眼
                        out.add(new Move(p, r, c, rr, cc, grid[rr][cc]));
                    }
                }
            }
            case ADVISOR -> {
                for (int[] d : DIRS4DIAG) {
                    stepTo(p, r, c, d[0], d[1], inPalace(p.color(), r + d[0], c + d[1]), out);
                }
            }
            case KING -> {
                for (int[] d : DIRS4) {
                    stepTo(p, r, c, d[0], d[1], inPalace(p.color(), r + d[0], c + d[1]), out);
                }
            }
            case PAWN -> {
                stepTo(p, r, c, fwd, 0, true, out);
                if (crossedRiver(p.color(), r)) {
                    stepTo(p, r, c, 0, -1, true, out);
                    stepTo(p, r, c, 0, 1, true, out);
                }
            }
        }
    }

    private static final int[][] DIRS4 = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final int[][] DIRS4DIAG = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};

    private void slide(Piece p, int r, int c, int dr, int dc, List<Move> out) {
        int rr = r + dr;
        int cc = c + dc;
        while (inBounds(rr, cc)) {
            Piece t = grid[rr][cc];
            if (t == null) {
                out.add(new Move(p, r, c, rr, cc, null));
            } else {
                if (t.color() != p.color()) {
                    out.add(new Move(p, r, c, rr, cc, t));
                }
                break;
            }
            rr += dr;
            cc += dc;
        }
    }

    private void stepTo(Piece p, int r, int c, int dr, int dc, boolean targetOk, List<Move> out) {
        int rr = r + dr;
        int cc = c + dc;
        if (targetOk && inBounds(rr, cc) && !ownAt(rr, cc, p.color())) {
            out.add(new Move(p, r, c, rr, cc, grid[rr][cc]));
        }
    }

    private boolean ownAt(int r, int c, StoneColor color) {
        Piece t = grid[r][c];
        return t != null && t.color() == color;
    }

    /** 红方半场 row 5..9，黑方半场 row 0..4（象的活动范围）。 */
    private static boolean ownHalf(StoneColor color, int row) {
        return color == RED ? row >= 5 : row <= 4;
    }

    /** 兵是否过了河：红兵 row <= 4，黑兵 row >= 5。 */
    private static boolean crossedRiver(StoneColor color, int row) {
        return color == RED ? row <= 4 : row >= 5;
    }

    /** 九宫：列 3..5；红宫 row 7..9，黑宫 row 0..2。 */
    private static boolean inPalace(StoneColor color, int row, int col) {
        if (col < 3 || col > 5) {
            return false;
        }
        return color == RED ? row >= 7 : row <= 2;
    }

    // ------------------------------------------------------------------
    // 将军判定
    // ------------------------------------------------------------------

    /** 当前轮到的一方是否被将军（含飞将照面）。 */
    public boolean inCheck(StoneColor color) {
        if (kingsFacing(color)) {
            return true;
        }
        int[] k = kingPos(color);
        if (k == null) {
            return false;
        }
        int kr = k[0];
        int kc = k[1];
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece p = grid[r][c];
                if (p != null && p.color() != color && attacksTarget(p, r, c, kr, kc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private int[] kingPos(StoneColor color) {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece p = grid[r][c];
                if (p != null && p.color() == color && p.kind() == Kind.KING) {
                    return new int[]{r, c};
                }
            }
        }
        return null;
    }

    /**
     * p 是否"攻击"着 (tr, tc)（几何判定，不管那颗子实际是什么）。
     * 飞将照面单独在 {@link #inCheck} 里判：两 king 同列且中间无子。
     */
    public boolean attacksTarget(Piece p, int fr, int fc, int tr, int tc) {
        if (!inBounds(tr, tc) || (tr == fr && tc == fc)) {
            return false;
        }
        int dr = tr - fr;
        int dc = tc - fc;
        int adr = Math.abs(dr);
        int adc = Math.abs(dc);
        boolean sameLine = dr == 0 || dc == 0;
        switch (p.kind()) {
            case ROOK -> {
                return sameLine && countBetween(fr, fc, tr, tc) == 0;
            }
            case CANNON -> {
                return sameLine && countBetween(fr, fc, tr, tc) == 1;
            }
            case KNIGHT -> {
                if (!((adr == 2 && adc == 1) || (adr == 1 && adc == 2))) {
                    return false;
                }
                int legR = adr == 2 ? fr + dr / 2 : fr;
                int legC = adc == 2 ? fc + dc / 2 : fc;
                return grid[legR][legC] == null;
            }
            case BISHOP -> {
                return adr == 2 && adc == 2
                        && grid[fr + dr / 2][fc + dc / 2] == null
                        && ownHalf(p.color(), tr);
            }
            case ADVISOR -> {
                return adr == 1 && adc == 1 && inPalace(p.color(), tr, tc);
            }
            case KING -> {
                return adr + adc == 1;
            }
            case PAWN -> {
                int fwd = p.color() == RED ? -1 : 1;
                if (dr == fwd && dc == 0) {
                    return true;
                }
                return dr == 0 && adc == 1 && crossedRiver(p.color(), fr);
            }
        }
        return false;
    }

    /** (fr,fc) 与 (tr,tc) 同行/同列之间夹着几个子（不含两端）。 */
    private int countBetween(int fr, int fc, int tr, int tc) {
        int n = 0;
        int stepR = Integer.signum(tr - fr);
        int stepC = Integer.signum(tc - fc);
        int r = fr + stepR;
        int c = fc + stepC;
        while (r != tr || c != tc) {
            if (grid[r][c] != null) {
                n++;
            }
            r += stepR;
            c += stepC;
        }
        return n;
    }

    /** 两将是否照面（飞将）：同列且中间无子。 */
    private boolean kingsFacing(StoneColor color) {
        int[] mine = kingPos(color);
        int[] theirs = kingPos(color.opposite());
        return mine != null && theirs != null && mine[1] == theirs[1]
                && countBetween(mine[0], mine[1], theirs[0], theirs[1]) == 0;
    }
}