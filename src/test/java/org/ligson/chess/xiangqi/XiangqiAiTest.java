package org.ligson.chess.xiangqi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ligson.chess.core.AiLevel;
import org.ligson.chess.core.Profile;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;
import org.ligson.chess.xiangqi.XiangqiEngine.Kind;
import org.ligson.chess.xiangqi.XiangqiEngine.Move;
import org.ligson.chess.xiangqi.XiangqiEngine.Piece;
import org.ligson.chess.xiangqi.XiangqiEngine.XMove;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 象棋 AI：三档都出合法着法、白车必吃、高级开局库、对演冒烟。
 */
class XiangqiAiTest {

    private static final StoneColor R = XiangqiEngine.RED;
    private static final StoneColor K = XiangqiEngine.BLACKSIDE;

    @TempDir
    Path dir;

    private Profile profile() {
        return new Profile(dir.resolve("xiangqi.properties"));
    }

    private boolean matches(List<Move> legal, XMove m) {
        return legal.stream().anyMatch(x ->
                x.fr() == m.fr() && x.fc() == m.fc() && x.tr() == m.tr() && x.tc() == m.tc());
    }

    @Test
    void allLevelsReturnLegalMoveFromStart() {
        for (AiLevel level : AiLevel.values()) {
            XiangqiEngine e = new XiangqiEngine();
            XiangqiAi ai = new XiangqiAi(level, profile());
            Stone s = ai.nextMove(e, R);
            assertNotNull(s, level + " 应出一手");
            XMove m = XiangqiEngine.decode(s);
            assertTrue(matches(e.legalMoves(R), m), level + " 应回合法着法: " + m);
        }
    }

    /** 黑车对红车无根对车：三档都应该吃。 */
    private XiangqiEngine freeRookSetup() {
        XiangqiEngine e = new XiangqiEngine();
        e.clear();
        e.place(new Piece(R, Kind.KING), 9, 3);
        e.place(new Piece(K, Kind.KING), 0, 4);
        e.place(new Piece(R, Kind.ROOK), 5, 0);
        e.place(new Piece(K, Kind.ROOK), 5, 4);
        e.move(9, 3, 8, 3);   // 红帅动一步，轮到黑
        return e;
    }

    @Test
    void allLevelsTakeTheFreeRook() {
        for (AiLevel level : AiLevel.values()) {
            XiangqiEngine e = freeRookSetup();
            XiangqiAi ai = new XiangqiAi(level, profile());
            Stone s = ai.nextMove(e, K);
            XMove m = XiangqiEngine.decode(s);
            assertTrue(matches(e.legalMoves(K), m), level + " 应回合法着法");
            Move played = e.move(m);
            assertNotNull(played.captured(), level + ": 应吃掉 (5,0) 的红车");
            assertEquals(Kind.ROOK, played.captured().kind());
            assertEquals(new XMove(5, 4, 5, 0), m, level + ": 黑车 (5,4) 吃 (5,0)");
        }
    }

    @Test
    void advancedFollowsOpeningBook() {
        Profile profile = profile();
        XiangqiEngine e = new XiangqiEngine();
        e.move(7, 1, 7, 4);   // 人类首手：红炮平到河口线
        // 库里的应招：黑炮 (2,7) 平 (2,4)（合法滑步）
        XMove bookReply = new XMove(2, 7, 2, 4);
        Stone reply = XiangqiEngine.encode(bookReply);
        profile.recordOpening(new Stone(null, 7, 1), reply);
        profile.recordOpening(new Stone(null, 7, 1), reply);   // >= 2 次才可信

        XiangqiAi ai = new XiangqiAi(AiLevel.ADVANCED, profile);
        Stone s = ai.nextMove(e, K);
        assertEquals(bookReply, XiangqiEngine.decode(s), "应跟着开局库走");
        assertTrue(matches(e.legalMoves(K), bookReply), "库着法本身要合法");
    }

    @Test
    void bookNeedsTwoOccurrences() {
        Profile profile = profile();
        XiangqiEngine e = new XiangqiEngine();
        e.move(7, 1, 7, 4);
        profile.recordOpening(new Stone(null, 7, 1), XiangqiEngine.encode(new XMove(2, 7, 2, 4)));
        // 只出现 1 次 -> 不信，走搜索（也得是合法着法）
        XiangqiAi ai = new XiangqiAi(AiLevel.ADVANCED, profile);
        XMove m = XiangqiEngine.decode(ai.nextMove(e, K));
        assertTrue(matches(e.legalMoves(K), m));
    }

    @Test
    void smokeGameAllMovesLegal() {
        XiangqiEngine e = new XiangqiEngine();
        XiangqiAi red = new XiangqiAi(AiLevel.BEGINNER, profile());
        XiangqiAi black = new XiangqiAi(AiLevel.ADVANCED, profile());
        long t0 = System.currentTimeMillis();
        for (int i = 0; i < 10; i++) {
            StoneColor turn = e.currentTurn();
            XiangqiAi ai = turn == R ? red : black;
            Stone s = ai.nextMove(e, turn);
            assertNotNull(s);
            XMove m = XiangqiEngine.decode(s);
            assertTrue(matches(e.legalMoves(turn), m),
                    "第 " + i + " 手应合法: " + m + " (" + turn + ")");
            e.move(m);
            assertFalse(e.isOver(), "前 10 手不至于终局");
        }
        assertEquals(10, e.moveCount());
        assertTrue(System.currentTimeMillis() - t0 < 30_000, "高级档别磨蹭");
    }
}