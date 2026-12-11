package org.ligson.chess.core;

import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;

/**
 * 电脑玩家：给定局面选一手，**只选不落**（落子由 UI 宿主统一做，
 * 便于记录历史/画像/悔棋）。返回 null 表示放弃（pass，围棋用）。
 */
public interface Ai {

    Stone nextMove(GameEngine engine, StoneColor color);
}