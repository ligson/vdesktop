package org.ligson.chess.core;

import org.ligson.chess.model.StoneColor;

import java.util.List;

/**
 * 棋类对局的规则状态（棋盘 + 落子历史）。每种棋提供一个实现
 * （五子棋 {@code GomokuEngine}、围棋 {@code GoEngine}），
 * AI 与 UI 都只通过本接口读棋盘，规则细节各自封装。
 */
public interface GameEngine {

    /** 棋盘线数（五子棋 15、围棋 19）。 */
    int size();

    boolean inBounds(int row, int col);

    /** 交叉点上的棋子颜色，空为 null。 */
    StoneColor stoneAt(int row, int col);

    boolean isEmpty(int row, int col);

    /** 当前该谁走（黑先轮流）。 */
    StoneColor currentTurn();

    /** 已落的子数（含 pass 视实现而定）。 */
    int moveCount();

    /** 终局判定（五子棋看连五/下满，围棋看双 pass 后数子）。 */
    boolean isOver();

    /** 悔掉最后一手（悔棋用；细节各自实现：五子棋去末手 / 围棋重演历史）。 */
    void undoStep();

    /** 历史序列化：供会话存档/读档重演。 */
    List<String> historyTokens();

    /** 按 token 序列重演一局（读档用）。 */
    void restore(List<String> tokens);
}