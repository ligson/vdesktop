package org.ligson.chess.go;

import org.ligson.chess.core.GameEngine;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 围棋引擎：19x19，提子 / 自杀禁着 / 劫（单劫）/ 双 pass 终局 / 中国规则数子（子空皆地 + 贴目 7.5）。
 *
 * 历史是唯一的真相来源：悔棋与读档都靠重演历史 token 复原，
 * 所以提子、劫点、贴目这些状态不需要单独存快照。
 * 高级 AI 的蒙特卡洛演播在 {@link #snapshot()} 的副本上跑，不碰主盘。
 */
public final class GoEngine implements GameEngine {

    public static final int SIZE = 19;
    /** 中国规则贴目（白方），0.5 尾数避免和局。 */
    public static final double KOMI = 7.5;

    private static final int[][] NEIGHBORS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    /** 一手棋：pass 或落子 + 当时提掉的子（重演时复算，留作记录）。 */
    public record GoMove(StoneColor color, int row, int col, boolean pass, List<Stone> captured) {
    }

    private StoneColor[][] grid = newGrid();
    private final List<GoMove> history = new ArrayList<>();
    /** 各方提掉的子数（blackPrisoners = 黑提掉的白子数）。 */
    private int blackPrisoners;
    private int whitePrisoners;
    private int koRow = -1;
    private int koCol = -1;
    private int passCount;
    private boolean over;
    private double scoreBlack;
    private double scoreWhite;

    private static StoneColor[][] newGrid() {
        return new StoneColor[SIZE][SIZE];
    }

    /** 空盘开局。 */
    public GoEngine() {
    }

    private GoEngine(StoneColor[][] grid, List<GoMove> history, int blackPrisoners, int whitePrisoners,
                     int koRow, int koCol, int passCount, boolean over) {
        this.grid = grid;
        this.history.addAll(history);
        this.blackPrisoners = blackPrisoners;
        this.whitePrisoners = whitePrisoners;
        this.koRow = koRow;
        this.koCol = koCol;
        this.passCount = passCount;
        this.over = over;
    }

    // ------------------------------------------------------------------
    // 棋盘查询
    // ------------------------------------------------------------------

    @Override
    public int size() {
        return SIZE;
    }

    @Override
    public boolean inBounds(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }

    @Override
    public StoneColor stoneAt(int row, int col) {
        if (!inBounds(row, col)) {
            return null;
        }
        return grid[row][col];
    }

    @Override
    public boolean isEmpty(int row, int col) {
        return inBounds(row, col) && grid[row][col] == null;
    }

    @Override
    public StoneColor currentTurn() {
        if (history.isEmpty()) {
            return StoneColor.BLACK;
        }
        return history.get(history.size() - 1).color().opposite();
    }

    @Override
    public int moveCount() {
        return history.size();
    }

    @Override
    public boolean isOver() {
        return over;
    }

    public int passCount() {
        return passCount;
    }

    /** 劫点坐标（无劫返回 null）。 */
    public int[] koPoint() {
        return koRow < 0 ? null : new int[]{koRow, koCol};
    }

    /** color 方提掉的对方子数。 */
    public int prisoners(StoneColor color) {
        return color == StoneColor.BLACK ? blackPrisoners : whitePrisoners;
    }

    public double scoreBlack() {
        return scoreBlack;
    }

    public double scoreWhite() {
        return scoreWhite;
    }

    /** 当前盘面直接数子（演播截断时用，不落终局标记）。 */
    public void scoreNow() {
        score();
    }

    /** {黑, 白} 比分（白已含贴目）。 */
    public double[] scored() {
        return new double[]{scoreBlack, scoreWhite};
    }

    /** 最后一手（含 pass），空盘返回 null。 */
    public GoMove lastMove() {
        return history.isEmpty() ? null : history.get(history.size() - 1);
    }

    /**
     * 该点是不是 color 的真眼：四邻全是己子（MC 演播不填眼用）。
     */
    public boolean isEye(StoneColor color, int row, int col) {
        for (int[] d : NEIGHBORS) {
            int r = row + d[0];
            int c = col + d[1];
            if (!inBounds(r, c) || grid[r][c] != color) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 落子 / pass / 悔棋
    // ------------------------------------------------------------------

    /**
     * 落子 legality 预检（UI 用）：没终局、点空、非劫点。
     * 自杀着在这里不拦（要模拟提子后才知道），由 {@link #play} 返回 -1。
     */
    public boolean canPlay(int row, int col) {
        if (over || !isEmpty(row, col)) {
            return false;
        }
        return !(row == koRow && col == koCol);
    }

    /**
     * color 落在 (row, col)：提掉无气敌块，禁自杀，更新劫点。
     *
     * @return 提掉的子数；-1 表示非法（已占/劫点/自杀）。
     */
    public int play(StoneColor color, int row, int col) {
        if (!canPlay(row, col)) {
            return -1;
        }
        grid[row][col] = color;
        List<Stone> captured = captureEnemyGroups(color, row, col);
        if (captured.isEmpty() && groupLibertiesAt(color, row, col) == 0) {
            grid[row][col] = null;   // 自杀禁着
            return -1;
        }
        finalizeMove(color, row, col, captured);
        return captured.size();
    }

    /**
     * 放弃一手；连续两次 pass 终局并数子。
     */
    public void pass(StoneColor color) {
        if (over) {
            return;
        }
        history.add(new GoMove(color, -1, -1, true, List.of()));
        passCount++;
        koRow = -1;
        koCol = -1;
        if (passCount >= 2) {
            over = true;
            score();
        }
    }

    /**
     * 悔掉最后一手（重演复原：提子/劫点/数子状态全部重算）。
     */
    public void undo() {
        if (history.isEmpty()) {
            return;
        }
        history.remove(history.size() - 1);
        rebuild();
    }

    @Override
    public void undoStep() {
        undo();
    }

    private void finalizeMove(StoneColor color, int row, int col, List<Stone> captured) {
        if (color == StoneColor.BLACK) {
            blackPrisoners += captured.size();
        } else {
            whitePrisoners += captured.size();
        }
        // 单劫：恰好提一子、己方落子块孤子且只有一气 -> 劫点在被提处
        if (captured.size() == 1 && groupSize(color, row, col) == 1 && groupLibertiesAt(color, row, col) == 1) {
            koRow = captured.get(0).row();
            koCol = captured.get(0).col();
        } else {
            koRow = -1;
            koCol = -1;
        }
        history.add(new GoMove(color, row, col, false, captured));
        passCount = 0;
        over = false;
    }

    // ------------------------------------------------------------------
    // 气 / 块 / 提子
    // ------------------------------------------------------------------

    /** 提掉 (row, col) 周围所有无气的对方块，返回被提的子。 */
    private List<Stone> captureEnemyGroups(StoneColor color, int row, int col) {
        List<Stone> captured = new ArrayList<>();
        boolean[][] seen = newSeen();
        for (int[] d : NEIGHBORS) {
            int r = row + d[0];
            int c = col + d[1];
            if (!inBounds(r, c) || grid[r][c] != color.opposite() || seen[r][c]) {
                continue;
            }
            List<Stone> group = floodGroup(color.opposite(), r, c, seen);
            if (groupLibertiesOf(group) == 0) {
                for (Stone s : group) {
                    grid[s.row()][s.col()] = null;
                    captured.add(s);
                }
            }
        }
        return captured;
    }

    /** 以 (row, col) 己子为源的块（含自身）。 */
    private List<Stone> floodGroup(StoneColor color, int row, int col, boolean[][] seen) {
        List<Stone> group = new ArrayList<>();
        List<int[]> stack = new ArrayList<>();
        stack.add(new int[]{row, col});
        seen[row][col] = true;
        while (!stack.isEmpty()) {
            int[] cur = stack.remove(stack.size() - 1);
            group.add(new Stone(color, cur[0], cur[1]));
            for (int[] d : NEIGHBORS) {
                int r = cur[0] + d[0];
                int c = cur[1] + d[1];
                if (inBounds(r, c) && !seen[r][c] && grid[r][c] == color) {
                    seen[r][c] = true;
                    stack.add(new int[]{r, c});
                }
            }
        }
        return group;
    }

    /** 某块的气数（相邻空点去重计数）。 */
    private int groupLibertiesOf(List<Stone> group) {
        boolean[][] liberty = newSeen();
        int count = 0;
        for (Stone s : group) {
            for (int[] d : NEIGHBORS) {
                int r = s.row() + d[0];
                int c = s.col() + d[1];
                if (inBounds(r, c) && grid[r][c] == null && !liberty[r][c]) {
                    liberty[r][c] = true;
                    count++;
                }
            }
        }
        return count;
    }

    /** (row, col) 所在己块的块大小。 */
    private int groupSize(StoneColor color, int row, int col) {
        return floodGroup(color, row, col, newSeen()).size();
    }

    /** (row, col) 所在己块（AI 救打吃/评分用）。 */
    public List<Stone> groupAt(StoneColor color, int row, int col) {
        return floodGroup(color, row, col, newSeen());
    }

    /** (row, col) 所在己块的气数（AI 评分/救打吃用）。 */
    public int groupLibertiesAt(StoneColor color, int row, int col) {
        return groupLibertiesOf(floodGroup(color, row, col, newSeen()));
    }

    private static boolean[][] newSeen() {
        return new boolean[SIZE][SIZE];
    }

    // ------------------------------------------------------------------
    // 数子（中国规则：子空皆地，白贴目 7.5）
    // ------------------------------------------------------------------

    private void score() {
        boolean[][] seen = newSeen();
        int blackStones = 0;
        int whiteStones = 0;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                StoneColor st = grid[r][c];
                if (st == StoneColor.BLACK) {
                    blackStones++;
                } else if (st == StoneColor.WHITE) {
                    whiteStones++;
                }
            }
        }
        int blackTerritory = 0;
        int whiteTerritory = 0;
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (grid[r][c] != null || seen[r][c]) {
                    continue;
                }
                // 空点区域 flood：只被一方子包围才算该方的地
                List<int[]> region = new ArrayList<>();
                boolean borderBlack = false;
                boolean borderWhite = false;
                List<int[]> stack = new ArrayList<>();
                stack.add(new int[]{r, c});
                seen[r][c] = true;
                while (!stack.isEmpty()) {
                    int[] cur = stack.remove(stack.size() - 1);
                    region.add(cur);
                    for (int[] d : NEIGHBORS) {
                        int nr = cur[0] + d[0];
                        int nc = cur[1] + d[1];
                        if (!inBounds(nr, nc)) {
                            continue;
                        }
                        StoneColor st = grid[nr][nc];
                        if (st == null) {
                            if (!seen[nr][nc]) {
                                seen[nr][nc] = true;
                                stack.add(new int[]{nr, nc});
                            }
                        } else if (st == StoneColor.BLACK) {
                            borderBlack = true;
                        } else {
                            borderWhite = true;
                        }
                    }
                }
                if (borderBlack && !borderWhite) {
                    blackTerritory += region.size();
                } else if (borderWhite && !borderBlack) {
                    whiteTerritory += region.size();
                }
            }
        }
        scoreBlack = blackStones + blackTerritory;
        scoreWhite = whiteStones + whiteTerritory + KOMI;
    }

    // ------------------------------------------------------------------
    // 历史序列化 / 重演 / 快照
    // ------------------------------------------------------------------

    @Override
    public List<String> historyTokens() {
        List<String> tokens = new ArrayList<>(history.size());
        for (GoMove m : history) {
            tokens.add(m.pass() ? "P" : m.row() + "." + m.col());
        }
        return tokens;
    }

    @Override
    public void restore(List<String> tokens) {
        history.clear();
        rebuild();
        for (String token : tokens) {
            if (token.equals("P")) {
                pass(currentTurn());
            } else {
                String[] parts = token.split("\\.");
                play(currentTurn(), Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
            }
        }
    }

    /** 清空盘面按历史重演（悔棋与读档共用）。 */
    private void rebuild() {
        grid = newGrid();
        blackPrisoners = 0;
        whitePrisoners = 0;
        koRow = -1;
        koCol = -1;
        passCount = 0;
        over = false;
        scoreBlack = 0;
        scoreWhite = 0;
        List<GoMove> moves = new ArrayList<>(history);
        history.clear();
        for (GoMove m : moves) {
            if (m.pass()) {
                pass(m.color());
            } else {
                play(m.color(), m.row(), m.col());
            }
        }
    }

    /**
     * 深拷贝快照（高级 AI 蒙特卡洛演播用）：盘面 + 状态复制，历史记录不可变共享。
     */
    public GoEngine snapshot() {
        StoneColor[][] copy = new StoneColor[SIZE][SIZE];
        for (int r = 0; r < SIZE; r++) {
            copy[r] = grid[r].clone();
        }
        return new GoEngine(copy, history, blackPrisoners, whitePrisoners, koRow, koCol, passCount, over);
    }

    public List<GoMove> historyMoves() {
        return Collections.unmodifiableList(history);
    }
}