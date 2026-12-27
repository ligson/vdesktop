package org.ligson.chess.mahjong;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Game;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;

/**
 * 中国麻将棋种：国标打法、不能吃、8 番起和。
 * 人类固定坐东（座 0，庄），面板画布 996x772 靠 boardRows/Cols + cellSize 撑出来。
 */
public class MahjongGame implements Game {

    @Override
    public String id() {
        return "mahjong";
    }

    @Override
    public String label() {
        return "中国麻将";
    }

    @Override
    public String tagline() {
        return "默认无吃无番推倒胡 · 可选择其他玩法";
    }

    @Override
    public int boardSize() {
        return 13;
    }

    @Override
    public int boardRows() {
        return 13;
    }

    @Override
    public int boardCols() {
        return 17;
    }

    @Override
    public String humanSide() {
        return "人类坐东做庄";
    }

    @Override
    public int[][] starPoints() {
        return new int[0][];   // 麻将不画网格
    }

    @Override
    public GameEngine newEngine() {
        return new MahjongEngine();
    }

    @Override
    public Ai newAi(AiLevel level, Profile profile) {
        return new MahjongBot(level, profile);
    }
}
