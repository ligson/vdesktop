package org.ligson.chess.core;

import org.ligson.chess.gomoku.GomokuEngine;
import org.ligson.chess.model.Axis;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 高级 AI 的"进化画像"：统计人类的下棋习惯，持久化到磁盘，跨局修正 AI 的评估。
 * 每种棋一份档案文件（键结构相同，棋盘大小作为参数传入）。
 *
 * 记录的内容：
 * - 区域偏好：人类每手落在 3x3 九宫格的哪个区；
 * - 轴向偏好（五子棋）：人类每手沿哪个轴向连子（横/竖/两斜）；
 * - 对局战绩：胜/负/平 -> 自适应防守权重；
 * - 开局库：人类首手 -> AI 应招的历史计数。
 *
 * 高级 AI 消费方式：
 * - 区域亲和度 -> 候选点加分（偏向去人类爱下的区域组织进攻/封堵）；
 * - 轴向亲和度 -> 人类威胁评分按轴向加权（人类常连的轴上威胁更被重视）；
 * - 人类胜率   -> 防守权重在 [0.6, 1.1] 间自适应；
 * - 开局库     -> 直接套用历史应招。
 */
public class Profile {

    private static final int ZONES = 9;
    private static final int AXES = 4;
    private static final String KEY_GAMES = "games";
    private static final String KEY_HUMAN_WINS = "humanWins";
    private static final String KEY_AI_WINS = "aiWins";
    private static final String KEY_DRAWS = "draws";

    private final Path file;
    private final Properties props = new Properties();

    /** 默认：~/.shoutan/gomoku-profile.properties，首跑时迁移老档案 ~/.gomoku/ai-profile.properties。 */
    public Profile() {
        this(Path.of(System.getProperty("user.home"), ".shoutan", "gomoku-profile.properties"),
                Path.of(System.getProperty("user.home"), ".gomoku", "ai-profile.properties"));
    }

    public Profile(Path file) {
        this(file, null);
    }

    /**
     * @param legacy 老档案路径（文件不存在时回退读取，仅一次性兼容）
     */
    public Profile(Path file, Path legacy) {
        this.file = file;
        if (Files.exists(file)) {
            load(file);
        } else if (legacy != null && Files.exists(legacy)) {
            load(legacy);
        }
    }

    private void load(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            props.load(in);
        } catch (IOException e) {
            // 画像损坏就当新的
        }
    }

    public void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                props.store(out, "ShouTan AI profile - evolved from human play");
            }
        } catch (IOException e) {
            // 写不进去就算了
        }
    }

    // ------------------------------------------------------------------
    // 记录
    // ------------------------------------------------------------------

    /**
     * 记录人类一手（五子棋）：区域计数 + 轴向计数（该手沿某轴向已有 >=2 连时计入该轴）。
     */
    public void recordHumanMove(GomokuEngine board, Stone s) {
        recordZone(board.size(), s);
        int bestAxis = -1;
        int bestRun = 1;
        for (Axis axis : Axis.values()) {
            int run = 1;
            run += countDir(board, s, axis.dRow(), axis.dCol());
            run += countDir(board, s, -axis.dRow(), -axis.dCol());
            if (run > bestRun) {
                bestRun = run;
                bestAxis = axis.ordinal();
            }
        }
        if (bestAxis >= 0) {
            inc("axis." + bestAxis);
        }
    }

    /**
     * 记录人类一手（通用）：只记区域偏好，围棋用。
     */
    public void recordZone(int boardSize, Stone s) {
        inc("zone." + zone(boardSize, s.row(), s.col()));
    }

    private int countDir(GomokuEngine board, Stone s, int dRow, int dCol) {
        int n = 0;
        int r = s.row() + dRow;
        int c = s.col() + dCol;
        while (board.inBounds(r, c) && board.stoneAt(r, c) == s.color()) {
            n++;
            r += dRow;
            c += dCol;
        }
        return n;
    }

    /**
     * 记录开局库：人类首手 -> AI 应招。
     */
    public void recordOpening(Stone humanFirst, Stone aiReply) {
        inc("book." + humanFirst.row() + "." + humanFirst.col()
                + "." + aiReply.row() + "." + aiReply.col());
    }

    /**
     * 记录一局结果：winner 为 null 表示平局/和局。
     */
    public void recordResult(StoneColor winner) {
        inc(KEY_GAMES);
        if (winner == null) {
            inc(KEY_DRAWS);
        } else if (winner == StoneColor.BLACK) {
            inc(KEY_HUMAN_WINS);
        } else {
            inc(KEY_AI_WINS);
        }
    }

    private int get(String key) {
        return Integer.parseInt(props.getProperty(key, "0"));
    }

    private void inc(String key) {
        props.setProperty(key, String.valueOf(get(key) + 1));
    }

    // ------------------------------------------------------------------
    // 查询 / 亲和度
    // ------------------------------------------------------------------

    public int games() {
        return get(KEY_GAMES);
    }

    public int humanWins() {
        return get(KEY_HUMAN_WINS);
    }

    /**
     * 人类胜率 0..1（无对局时 0.5 居中，避免初始就极端防守）。
     */
    public double humanWinRate() {
        int g = games();
        if (g == 0) {
            return 0.5;
        }
        return (double) humanWins() / g;
    }

    /** 3x3 九宫格区号（行主序），区域划分随棋盘大小自适应。 */
    public int zone(int boardSize, int row, int col) {
        return (row * 3 / boardSize) * 3 + (col * 3 / boardSize);
    }

    public int zoneCount(int zone) {
        return get("zone." + zone);
    }

    public int humanMoveCount() {
        int total = 0;
        for (int z = 0; z < ZONES; z++) {
            total += zoneCount(z);
        }
        return total;
    }

    /**
     * 区域亲和度 0..1：人类在该区域的落子占比。
     */
    public double zoneAffinity(int boardSize, int zone) {
        int total = humanMoveCount();
        return total == 0 ? 0 : (double) zoneCount(zone) / total;
    }

    /**
     * 区域亲和度 -> 候选点加分（五子棋上限 4000，低于活三、高于眠三，
     * 只影响势均力敌时的取舍；围棋候选排序同理量级）。
     */
    public int zoneBonus(int boardSize, int row, int col) {
        return (int) Math.round(zoneAffinity(boardSize, zone(boardSize, row, col)) * 4000);
    }

    public int axisCount(int axis) {
        return get("axis." + axis);
    }

    /**
     * 轴向亲和度 [-1,1]：均匀分布为 0，人类全压一个轴为 1。
     */
    public double axisAffinity(int axis) {
        int total = 0;
        for (int a = 0; a < AXES; a++) {
            total += axisCount(a);
        }
        if (total == 0) {
            return 0;
        }
        double share = (double) axisCount(axis) / total;
        return Math.max(-1, Math.min(1, (share - 0.25) / 0.75));
    }

    /**
     * 防守权重：人类越常赢，AI 越谨慎。[0.6, 1.1]。
     */
    public double defenseWeight() {
        return Math.min(1.1, Math.max(0.6, 0.6 + 0.5 * humanWinRate()));
    }

    /**
     * 开局库：人类首手对应的历史应招（计数 >= 2 才可信），取计数最高者；无则 null。
     */
    public Stone bookReply(Stone humanFirst) {
        String prefix = "book." + humanFirst.row() + "." + humanFirst.col() + ".";
        Stone best = null;
        int bestCount = 2; // 至少出现过 2 次才算习惯
        for (String key : props.stringPropertyNames()) {
            if (!key.startsWith(prefix)) {
                continue;
            }
            String[] parts = key.substring(prefix.length()).split("\\.");
            int count = Integer.parseInt(props.getProperty(key));
            if (count >= bestCount) {
                bestCount = count;
                best = new Stone(null, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
            }
        }
        return best;
    }

    public Path file() {
        return file;
    }
}