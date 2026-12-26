package org.ligson.chess.mahjong;

import org.ligson.chess.core.Ai;

import java.util.List;

/**
 * 麻将在 Ai 接口上的形状：nextMove 不用（面板是驱动者，AI 只"选"不"放"）。
 * 信息防老千：实现只吃引擎的公开访问器（手牌/副露/牌河/墙余数）。
 */
public interface MahjongAi extends Ai {

    /** 自己回合（摸牌后）打哪张。 */
    int decideDiscard(MahjongEngine engine, int seat);

    /** 鸣牌窗口的决定；返回 null = 过。options 是 engine.claimOptions(seat)。 */
    MahjongEngine.Claim decideClaim(MahjongEngine engine, int seat,
                                    List<MahjongEngine.Claim> options);

    /** 自己回合的动作（自摸/暗杠/加杠）；null = 直接出牌。 */
    MahjongEngine.OwnOption decideOwn(MahjongEngine engine, int seat,
                                      List<MahjongEngine.OwnOption> options);
}