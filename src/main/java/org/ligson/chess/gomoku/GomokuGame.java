package org.ligson.chess.gomoku;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Game;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;

/**
 * 五子棋：15 路棋盘，连五即胜。
 */
public class GomokuGame implements Game {

    /** 星位 + 天元（15 路）。 */
    private static final int[][] STARS = {{3, 3}, {3, 11}, {7, 7}, {11, 3}, {11, 11}};

    @Override
    public String id() {
        return "gomoku";
    }

    @Override
    public String label() {
        return "五子棋";
    }

    @Override
    public String tagline() {
        return "15 路棋盘 · 连五即胜 · 人机对战";
    }

    @Override
    public int boardSize() {
        return GomokuEngine.SIZE;
    }

    @Override
    public int[][] starPoints() {
        return STARS;
    }

    @Override
    public GameEngine newEngine() {
        return new GomokuEngine();
    }

    @Override
    public Ai newAi(AiLevel level, Profile profile) {
        return new GomokuAi(level, profile);
    }
}