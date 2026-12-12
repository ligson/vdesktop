package org.ligson.chess.xiangqi;

import org.junit.jupiter.api.Test;
import org.ligson.chess.model.Stone;
import org.ligson.chess.model.StoneColor;
import org.ligson.chess.xiangqi.XiangqiEngine.Kind;
import org.ligson.chess.xiangqi.XiangqiEngine.Move;
import org.ligson.chess.xiangqi.XiangqiEngine.Piece;
import org.ligson.chess.xiangqi.XiangqiEngine.XMove;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 象棋规则引擎：开局摆法、各兵种走法（马腿/象眼/士宫/炮架/兵过河）、
 * 将军与飞将照面、将死/困毙、悔棋、棋谱往返、Stone 编解码。
 */
class XiangqiEngineTest {

    private static final StoneColor R = XiangqiEngine.RED;      // 红 = BLACK
    private static final StoneColor K = XiangqiEngine.BLACKSIDE; // 黑 = WHITE

    private XiangqiEngine fresh() {
        return new XiangqiEngine();
    }

    // ------------------------------------------------------------------
    // 摆法
    // ------------------------------------------------------------------

    @Test
    void initialSetupHas32Pieces() {
        XiangqiEngine e = fresh();
        int n = 0;
        int pawns = 0;
        for (int r = 0; r < 10; r++) {
            for (int c = 0; c < 9; c++) {
                Piece p = e.pieceAt(r, c);
                if (p != null) {
                    n++;
                    if (p.kind() == Kind.PAWN) {
                        pawns++;
                    }
                }
            }
        }
        assertEquals(32, n);
        assertEquals(10, pawns);
        assertEquals(new Piece(R, Kind.ROOK), e.pieceAt(9, 0));
        assertEquals(new Piece(K, Kind.ROOK), e.pieceAt(0, 8));
        assertEquals(new Piece(R, Kind.KING), e.pieceAt(9, 4));
        assertEquals(new Piece(K, Kind.KING), e.pieceAt(0, 4));
        assertEquals(new Piece(R, Kind.CANNON), e.pieceAt(7, 1));
        assertEquals(new Piece(R, Kind.CANNON), e.pieceAt(7, 7));
        assertEquals(new Piece(K, Kind.CANNON), e.pieceAt(2, 1));
        assertEquals(new Piece(K, Kind.CANNON), e.pieceAt(2, 7));
    }

    // ------------------------------------------------------------------
    // 走法
    // ------------------------------------------------------------------

    @Test
    void cannonSlidesAlongRow() {
        XiangqiEngine e = fresh();
        e.move(7, 1, 7, 5);
        assertEquals(new Piece(R, Kind.CANNON), e.pieceAt(7, 5));
        assertNull(e.pieceAt(7, 1));
        assertEquals(K, e.currentTurn());
    }

    @Test
    void cannonCapturesOverScreen() {
        XiangqiEngine e = fresh();
        // 红炮 (7,1) 沿列上行：(2,1) 黑炮当炮架，隔架吃 (0,1) 黑马
        e.move(7, 1, 0, 1);
        assertEquals(new Piece(R, Kind.CANNON), e.pieceAt(0, 1));
        assertEquals(new Piece(K, Kind.CANNON), e.pieceAt(2, 1), "炮架黑炮还在原地");
        assertNull(e.pieceAt(7, 1), "炮离开后起点应腾空（被吃子不留影子）");
        assertEquals(1, e.prisoners(K), "黑方被吃一子");

        // 生成端验证：(0,1) 是隔架吃，(2,1) 炮架本身走不进去
        List<Move> from = fresh().movesFrom(7, 1);
        assertTrue(from.stream().anyMatch(m ->
                        m.tr() == 0 && m.tc() == 1 && m.captured() != null),
                "(0,1) 黑马应是隔 (2,1) 炮的合法吃");
        assertFalse(from.stream().anyMatch(m -> m.tr() == 2 && m.tc() == 1),
                "炮架上的子吃不到");
    }

    @Test
    void cannonCannotCaptureFirstPiece() {
        XiangqiEngine e = fresh();
        // 红车 (5,0) 与黑卒 (3,0)：车不吃隔子——直接吃到第一个子没问题，
        // 这里验炮：红炮 (5,4) 正对黑卒 (3,4)，中间 (4,4) 无子 -> 吃不了
        e.place(new Piece(R, Kind.CANNON), 5, 4);
        assertFalse(e.movesFrom(5, 4).stream()
                        .anyMatch(m -> m.tr() == 3 && m.tc() == 4),
                "无炮架时炮吃不了第一个子");
        // 垫一个炮架 (4,4) 红兵？兵自己挡——放个黑卒当架：
        e.place(new Piece(K, Kind.PAWN), 4, 4);
        assertTrue(e.movesFrom(5, 4).stream()
                        .anyMatch(m -> m.tr() == 3 && m.tc() == 4),
                "有炮架 (3,4) 卒就能被吃？——不对，架在中间才吃得到");
    }

    @Test
    void knightLegBlock() {
        XiangqiEngine e = fresh();
        List<Move> moves = e.movesFrom(9, 1);
        assertEquals(2, moves.size(), "开局边马只有两跳");
        assertTrue(moves.stream().allMatch(m ->
                (m.tr() == 7 && (m.tc() == 0 || m.tc() == 2))));
        // 马腿 (8,1) 塞住 -> 两跳全废（(8,3) 那跳的马腿 (9,2) 本来就被窝心象堵着）
        e.place(new Piece(K, Kind.PAWN), 8, 1);
        assertTrue(e.movesFrom(9, 1).isEmpty());
    }

    @Test
    void bishopEyeBlocksAndStaysHome() {
        XiangqiEngine e = fresh();
        List<Move> moves = e.movesFrom(9, 2);
        assertEquals(2, moves.size());
        // 塞象眼 (8,3)
        e.place(new Piece(K, Kind.PAWN), 8, 3);
        assertEquals(1, e.movesFrom(9, 2).size());
        // 象不过河：飞田到 (5,x) 也不行
        XiangqiEngine e2 = fresh();
        e2.move(9, 2, 7, 0);
        List<Move> from = e2.movesFrom(7, 0);
        assertEquals(2, from.size(), "(5,2) 和 (9,2)");
        e2.move(7, 0, 5, 2);
        assertEquals(2, e2.movesFrom(5, 2).size(), "河界上只能回 fly 回本半场");
        assertTrue(e2.movesFrom(5, 2).stream().allMatch(m -> m.tr() >= 5));
    }

    @Test
    void advisorAndKingStayInPalace() {
        XiangqiEngine e = fresh();
        assertEquals(1, e.movesFrom(9, 3).size(), "红仕只有一跳 (8,4)");
        assertEquals(1, e.movesFrom(9, 4).size(), "红帅只有一步 (8,4)");
        // 帅出宫：放到 (9,2) 宫外的仕角
        XiangqiEngine e2 = fresh();
        e2.place(new Piece(R, Kind.KING), 9, 2);
        assertTrue(e2.movesFrom(9, 2).stream().allMatch(m -> m.tc() >= 3), "目标必须在宫列");
    }

    @Test
    void pawnGainsSidewaysAfterRiver() {
        XiangqiEngine e = fresh();
        assertEquals(1, e.movesFrom(6, 4).size(), "未过河兵只能向前");
        e.move(6, 4, 5, 4);
        assertEquals(1, e.movesFrom(5, 4).size(), "(5,4) 还没过河");
        e.move(5, 4, 4, 4);
        List<Move> moved = e.movesFrom(4, 4);
        assertEquals(3, moved.size(), "过河兵可以横着走");
        assertTrue(moved.stream().allMatch(m ->
                (m.tr() == 3 && m.tc() == 4) || (m.tr() == 4 && (m.tc() == 3 || m.tc() == 5))));
    }

    // ------------------------------------------------------------------
    // 将军 / 飞将
    // ------------------------------------------------------------------

    @Test
    void kingsFacingIsCheck() {
        XiangqiEngine e = fresh();
        e.clear();
        e.place(new Piece(R, Kind.KING), 9, 4);
        e.place(new Piece(K, Kind.KING), 0, 4);
        assertTrue(e.inCheck(R));
        assertTrue(e.inCheck(K), "照面是互相的");
        // 中间垫一个子就不照面
        e.place(new Piece(R, Kind.PAWN), 4, 4);
        assertFalse(e.inCheck(R));
        assertFalse(e.inCheck(K));
    }

    @Test
    void rookChecksDownFile() {
        XiangqiEngine e = fresh();
        e.clear();
        e.place(new Piece(R, Kind.KING), 9, 4);
        e.place(new Piece(K, Kind.KING), 0, 3);
        e.place(new Piece(K, Kind.ROOK), 5, 4);
        assertTrue(e.inCheck(R), "黑车沿列照将");
    }

    @Test
    void flyingGeneralMakesMoveIllegal() {
        // 红帅 (9,4) 黑将 (0,4) 同列，中间只有红车 (5,4) 挡着：
        // 车横着挪开 -> 照面 -> 送将，非法
        XiangqiEngine e = fresh();
        e.clear();
        e.place(new Piece(R, Kind.KING), 9, 4);
        e.place(new Piece(K, Kind.KING), 0, 4);
        e.place(new Piece(R, Kind.ROOK), 5, 4);
        assertTrue(e.movesFrom(5, 4).stream()
                        .anyMatch(m -> m.tr() == 5 && m.tc() == 0),
                "伪合法里有横移");
        assertTrue(e.legalMoves(R).stream()
                        .noneMatch(m -> m.tr() == 5 && m.tc() == 0),
                "横移露帅照面，被过滤");
        // 竖着走还行（挡住照面/吃将）
        assertTrue(e.legalMoves(R).stream()
                .anyMatch(m -> m.tc() == 4 && m.tr() < 5));
    }

    // ------------------------------------------------------------------
    // 将死 / 困毙
    // ------------------------------------------------------------------

    @Test
    void twoRookLadderIsCheckmate() {
        XiangqiEngine e = fresh();
        e.clear();
        e.place(new Piece(R, Kind.KING), 9, 3);
        e.place(new Piece(K, Kind.KING), 0, 4);
        e.place(new Piece(R, Kind.ROOK), 1, 2);
        e.place(new Piece(R, Kind.ROOK), 5, 0);
        assertFalse(e.isOver());
        e.move(5, 0, 0, 0);   // 车到底线一将
        assertTrue(e.inCheck(K));
        assertTrue(e.legalMoves(K).isEmpty());
        assertTrue(e.isOver());
        assertEquals(R, e.winner(), "将死方获胜");
    }

    @Test
    void stalemateAlsoEndsGame() {
        XiangqiEngine e = fresh();
        e.clear();
        e.place(new Piece(R, Kind.KING), 9, 3);
        e.place(new Piece(K, Kind.KING), 0, 4);
        e.place(new Piece(R, Kind.ROOK), 5, 3);
        e.place(new Piece(R, Kind.ROOK), 5, 5);
        e.place(new Piece(R, Kind.ROOK), 1, 0);
        e.move(9, 3, 8, 3);   // 红帅动一步，轮到黑
        assertFalse(e.inCheck(K), "困毙不是将军");
        assertTrue(e.legalMoves(K).isEmpty(), "黑将三个方向全被看住");
        assertTrue(e.isOver());
        assertEquals(R, e.winner(), "困毙也算输");
    }

    // ------------------------------------------------------------------
    // 悔棋 / 棋谱 / 编解码
    // ------------------------------------------------------------------

    @Test
    void undoRestoresCapturedPiece() {
        XiangqiEngine e = fresh();
        e.move(7, 1, 2, 1);   // 隔卒吃炮
        assertEquals(1, e.prisoners(K));
        e.undoStep();
        assertEquals(new Piece(K, Kind.CANNON), e.pieceAt(2, 1));
        assertEquals(new Piece(R, Kind.CANNON), e.pieceAt(7, 1));
        assertEquals(0, e.prisoners(K));
        assertEquals(R, e.currentTurn());
    }

    @Test
    void tokensRoundTrip() {
        XiangqiEngine e = fresh();
        e.move(7, 1, 3, 1);   // 红炮上
        e.move(3, 4, 4, 4);   // 黑卒挺起
        List<String> tokens = e.historyTokens();
        assertEquals(2, tokens.size());

        XiangqiEngine restored = fresh();
        restored.restore(tokens);
        assertEquals(new Piece(R, Kind.CANNON), restored.pieceAt(3, 1));
        assertEquals(new Piece(K, Kind.PAWN), restored.pieceAt(4, 4));
        assertNull(restored.pieceAt(7, 1));
        assertEquals(R, restored.currentTurn(), "两手之后又该红走");
        assertEquals(e.historyTokens(), restored.historyTokens());
    }

    @Test
    void encodeDecodeRoundTrip() {
        XMove m = new XMove(7, 1, 2, 1);
        Stone s = XiangqiEngine.encode(m);
        assertEquals(m, XiangqiEngine.decode(s));
    }

    @Test
    void firstMoveLegalCountSanity() {
        XiangqiEngine e = fresh();
        List<Move> moves = e.legalMoves(R);
        // 手数一下没意义，看体量和不变量：都在盘内、都不吃自己的子
        assertTrue(moves.size() >= 25 && moves.size() <= 50, "开局合法着法体量: " + moves.size());
        for (Move m : moves) {
            assertTrue(e.inBounds(m.tr(), m.tc()));
            Piece target = e.pieceAt(m.tr(), m.tc());
            assertNotEquals(R, target == null ? null : target.color(), "不能预吃自己");
        }
    }
}