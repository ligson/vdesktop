package org.ligson.chess.xiangqi;

import org.ligson.chess.core.Ai;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Game;
import org.ligson.chess.core.GameEngine;
import org.ligson.chess.core.Profile;

/**
 * 中国象棋棋种：9 列 10 行，人类执红先行（面板把 BLACK 叫"红"）。
 */
public class XiangqiGame implements Game {

    @Override
    public String id() {
        return "xiangqi";
    }

    @Override
    public String label() {
        return "中国象棋";
    }

    @Override
    public String tagline() {
        return "九路十行 · 楚河汉界 · 将死获胜";
    }

    @Override
    public int boardSize() {
        return XiangqiEngine.ROWS;
    }

    @Override
    public int boardRows() {
        return XiangqiEngine.ROWS;
    }

    @Override
    public int boardCols() {
        return XiangqiEngine.COLS;
    }

    @Override
    public String humanSide() {
        return "人类执红先行";
    }

    @Override
    public int[][] starPoints() {
        return new int[0][];   // 象棋画炮位/兵位角标，不用星位
    }

    @Override
    public GameEngine newEngine() {
        return new XiangqiEngine();
    }

    @Override
    public Ai newAi(AiLevel level, Profile profile) {
        return new XiangqiAi(level, profile);
    }
}