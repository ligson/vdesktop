package org.ligson.chess.go;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Game;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;

/**
 * 围棋：19 路棋盘，提子/劫/双 pass 数子（中国规则贴目 7.5）。
 */
public class GoGame implements Game {

    /** 九个星位（19 路，0 基）。 */
    private static final int[][] STARS = {
            {3, 3}, {3, 9}, {3, 15},
            {9, 3}, {9, 9}, {9, 15},
            {15, 3}, {15, 9}, {15, 15},
    };

    @Override
    public String id() {
        return "go";
    }

    @Override
    public String label() {
        return "围棋";
    }

    @Override
    public String tagline() {
        return "19 路棋盘 · 提子围地 · 双 pass 数子";
    }

    @Override
    public int boardSize() {
        return GoEngine.SIZE;
    }

    @Override
    public int[][] starPoints() {
        return STARS;
    }

    @Override
    public GameEngine newEngine() {
        return new GoEngine();
    }

    @Override
    public Ai newAi(AiLevel level, Profile profile) {
        return new GoAi(level, profile);
    }
}