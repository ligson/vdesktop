package org.ligson.chess.core;

/**
 * 一种棋的自描述：大厅卡片、棋盘几何、规则引擎与 AI 的工厂。
 * 将来加第三种棋（象棋/跳棋…）= 新增一个实现 + 在 {@code App} 的列表里挂上。
 */
public interface Game {

    /** 存档/会话文件的键，如 "gomoku"、"go"。 */
    String id();

    /** 大厅与标题里的名字。 */
    String label();

    /** 大厅卡片上的一句话介绍。 */
    String tagline();

    /** 棋盘线数（五子棋 15、围棋 19）。 */
    int boardSize();

    /** 星位坐标对 {row, col}，画棋盘用。 */
    int[][] starPoints();

    GameEngine newEngine();

    Ai newAi(AiLevel level, Profile profile);
}