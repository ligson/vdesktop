# 手谈 · 中国麻将 详设（实现规格）

> 配套概设 `mahjong-design.md`：概设拍"规则口径与架构"，本文拍"实现"——
> 状态机迁移、算法伪码、token 文法、计番/排除表、AI 决策、UI 规格、测试清单。
> 概设里标"以规则书为准"的项，本文 §12 旋钮表逐条给出 v1 拍板值；
> 所有存疑项都落在 `FanRules.java` 的数据行里，核对规则书后改一行即可。

---

## 1. 牌编码与 Hand

```java
// mahjong/Tile.java —— 34 种 int 编码（静态常量池 34 个实例）
//  0..8  万1-9   9..17 筒1-9   18..26 索1-9
// 27..30 東 南 西 北          31 中  32 發  33 白
public record Tile(int id) {
    static Tile m(int rank); static Tile p(int); static Tile s(int); static Tile honor(int);
    Suit suit();               // M / P / S / WIND / DRAGON
    int rank();                // 数牌 1..9；字牌 0
    boolean yaouiu();          // 幺九牌：1/9/字
    static Tile parse(String token);   // "5m" "9p" "1s" "E" "Z" "F" "B"
    String token();            // 反向，token 与显示共用这套字母
}

// mahjong/Hand.java —— 手牌 = int[34] 计数数组的值对象
public final class Hand {
    int[] counts;
    void add(int tileId);  void remove(int tileId);
    int distinct();                          // 种数（七对/国士判定）
    boolean isSevenPairs();  boolean isThirteenOrphans();
    List<Decomposition> decompose();         // §4 拆牌枚举
}
```

牌河 = `List<Tile>`；副露 = `List<Meld>`；AI 与计番引擎全部只吃 `int[34]`。

## 2. 引擎状态机

### 2.1 Phase 与迁移表

```
SETUP ──发牌+庄先摸──> DRAW ──摸牌, 查自摸/暗杠/加杠──> DISCARD ──出牌──> CLAIM
   ^                    │ 自摸和 ──────────────> OVER        │             │
   │                    │ 暗杠/加杠 → 补牌回本家              │      ┌──────┼────────┐
   │                    v                                   v      v      v        v
   └──(再来一局)      OVER(和牌)                        无鸣→下家   碰→该家    杠→补牌
                                                          DRAW      DISCARD   →DRAW
                 墙(头)尽 + 最后一打无人鸣 ──> OVER(荒牌)
```

| Phase | 手中有效张 | 可发生 | 出口 |
|---|---|---|---|
| SETUP | 13 | 洗墙、发 13×4、庄(座0)摸第 1 张 | DRAW |
| DRAW | 14（摸后） | 自摸和？暗杠？加杠？ | 和→OVER；杠→补牌；否则 DISCARD |
| DISCARD | 14 | 出 1 张 | CLAIM |
| CLAIM | — | 其余三家算鸣牌选项 | 和→OVER；碰→该家 DISCARD；杠→补牌→该家 DISCARD；全过→下家 DRAW |

有效张 = 暗张数 + 3×副露数；和牌 = 14 有效张（4 面子 + 1 对）。

### 2.2 动作伪码

```
start(seed):
    wall = shuffle(0..135, seed)            // Collections.shuffle + new Random(seed)
    发牌: 4 家各 13（从墙头一人一张连发 13 轮）
    dealerSeat = 0;  prevailingWind = E;  turnSeat = 0
    beginTurn()

beginTurn():                                // 摸牌（自摸检查由调用方做）
    tile = wall[wallTop++]
    phase = DISCARD                          // 14 有效张
    return tile                              // UI 高亮"摸牌"；人类听牌 → 状态条列进张

canTsumo(seat):                             // DRAW 阶段自摸检查
    ctx = WinContext(hand+winTile=刚摸的张, selfDrawn=true, wallRemaining=…)
    return FanScorer.score(ctx).total >= 8   // 8 番门槛（§6.3）

discard(t, seat):
    rivers[seat] += t;  lastDiscard = t;  lastDiscardSeat = seat
    phase = CLAIM
    options[seat'] = claimOptions(seat', t)  for seat' in 下家三家
    resolveClaims()

claimOptions(seat, t):                      // 无吃：只有 和 / 明杠 / 碰
    opts = []
    if 手中 3×t 且有第 4 张来源: opts += KONG_OPEN   // 明杠（张唯一，无同级冲突）
    if winOn(seat, t) >= 8:        opts += WIN
    if 手中 2×t:                   opts += PON
    return opts

winOn(seat, t):                             // 点和番数（0 = 不能和/不够番）
    ctx = WinContext(hand + t, melds, winTile=t, selfDrawn=false,
                     prevailingWind=E, seatWind=seatWind(seat), wallRemaining=…)
    return FanScorer.score(ctx).total

resolveClaims(discarder s):                 // §2.3 优先级
    rons  = 有 WIN 的家;  kongs = 有 KONG_OPEN 的家;  pons = 有 PON 的家
    if rons.size() > 1: 取番高者, 平手取离放炮家近者     // 一炮一响
    if rons 非空:   applyRon  → OVER
    if kongs 非空:  applyOpenKong → supplement → DISCARD
    if pons 非空:   applyPon → 该家 DISCARD
    全过: turnSeat = (s+1)%4 → beginTurn()

applyPon(seat, t):
    hand -= 2×t;  melds[seat] += PON(t);  lastDiscard 从牌河移入副露显示
    turnSeat = seat;  phase = DISCARD        // 碰完直接出一张

applyOpenKong(seat, t):                     // 明杠
    hand -= 3×t;  melds[seat] += KONG_OPEN(t)
    payKong(others, 1)                      // 即时结算（§7）
    supplement(seat)

applyClosedKong(seat, t):                   // 暗杠（自己 DRAW 阶段，手中 4×t）
    hand -= 4×t;  melds[seat] += KONG_CLOSED(t)
    payKong(others, 2)
    supplement(seat)

applyAddedKong(seat, t):                    // 加杠（已有 PON(t) + 手中第 4 张）
    hand -= t;  melds[seat]: PON → KONG_ADDED(t)
    payKong(others, 1)
    robWindow(seat, t)                      // 抢杠: 其余三家查 winOn（同过 8 番门槛）
    if 无人抢: supplement(seat)             // 有人抢 → applyRobKong → OVER

supplement(seat):                           // 杠上补牌（从墙尾）
    if wallTail > wallTop:
        t2 = wall[--wallTail]
        if canTsumoWith(seat, t2):  → 杠上开花路径 (OVER)
        phase = DISCARD;  本轮 = 杠家摸补牌再出牌
    else:
        // 尾墙尽: 无补牌 → 杠家本轮直接结束, 不摸不打（§2.4 张数闭环）
        turnSeat = (seat+1)%4

settle():                                   // 终局
    result = FanScorer.score(finalCtx)      // 含门槛复核
    payoffs = §7 算分
    profile.recordResult(winner==0 ? BLACK : (荒牌 ? null : WHITE))
```

### 2.3 鸣牌解析细则

- 优先级 **和 > 杠 > 碰**；同级冲突：杠天然唯一（3 张在自家手 + 1 张在河 = 4 张封顶），
  碰可能两家都能——**离放炮家近者优先**（无吃的简化红利）。
- **一炮一响**（v1 拍板）：两家同时能和取番高者、平手取近者。MCR 竞赛的
  一炮多响留旋钮（§12）。
- 人类在窗口里几个选项都亮就都能点；P 键 = 过。

### 2.4 无补牌杠的张数闭环（最易写错的边角）

尾墙尽时杠：**无补牌、本轮不摸不打、直接交下家**。

```
核算: 杠家 10 暗张 + 1 杠(4 物理) = 14 物理张
      有效张 = 10 + 3 = 13，与未杠各家(13)对齐；
      下一轮正常摸牌 → 11 暗 + 3 = 14 有效 → 可和（9 暗成 3 面子+对 + 杠）。
反例（若杠后强行打一张）: 9 暗 + 3 = 12 有效, 永远差一张, AI 到死不能和。
```

单测必测：尾墙 0 张时杠，断言不变量
`有效张(seat) == 13` 对所有家成立，且杠家下一轮能正常进入 14 有效张。

### 2.5 GameEngine 名义方法

```java
size() -> 34;  inBounds -> false;  stoneAt -> null;  isEmpty -> false
currentTurn() -> turnSeat==0 ? BLACK : WHITE       // 宿主悔棋循环/文案用
moveCount() -> events.size();  isOver() -> phase==OVER
undoStep() -> 弹 events 末位后 rebuild()
```

## 3. Token 文法

```bnf
game    ::= seed event*
seed    ::= "#" <decimal long>                 ; 洗牌种子, 必为第 0 个
event   ::= discard | tsumo | ron | robkong | pon | kongopen | kongclosed | kongadded | wallgame
discard ::= "x" tile                           ; 家 = 当前 turnSeat, 隐含
tsumo   ::= "d" tile                           ; 自摸和, 家 = turnSeat, 隐含
ron     ::= "r" seat ":" tile                  ; 点和
robkong ::= "R" seat ":" tile                  ; 抢杠和
pon     ::= "p" seat
kongopen  ::= "k" seat ":" tile
kongclosed::= "K" seat ":" tile
kongadded ::= "a" seat ":" tile
wallgame  ::= "H"
tile    ::= [1-9] ("m"|"p"|"s") | "E"|"S"|"W"|"N" | "Z"|"F"|"B"
seat    ::= "0"|"1"|"2"|"3"
```

摸牌、杠上补牌**不入 token**（引擎按墙指针复算）；抢杠时 `a` 与 `R` 相邻出现。

```
示例（一手 20 来张的完整片段）:
#8234756102
x1m            庄(东/人类)开打 1m
x9s            南打 9s
p2             西碰 2s（碰完出牌）→ 下面跟一条 x
x5p            西出 5p
k0:5p          人类明杠 5p（补牌不入 token）
x5p?           —— 补牌后出的张, 照常 x
d3s            北自摸 3s 和（8 番起步的和牌）
另一例:
a1:7m          南加杠 7m
R2:7m          西抢杠和
```

**restore(tokens)**：取 seed 洗墙 → 逐 event 重放（每个 event 调与实时路径
相同的 `discard/applyPon/...` 入口）→ 终局 event 触发 `settle()`。
**undoStep**：弹末位 event → 清空重建 → 重放。计番确定性（同 seed 同手牌同分），
重演不漂移。`MahjongPanel.undo()` 覆写：弹到 `turnSeat==0 且 phase==DRAW`
再多弹一步（退掉那次摸牌，同 seed 重摸同一手）。

## 4. 拆牌枚举（和牌判定 & 计番的地基）

```
decompose(hand[34]) -> List<Decomposition>
Decomposition = { List<Meld> sets (PUNG/CHOW), int pairTile }

recurse(counts, k):                        // k = 已取出面子数
    i = 第一个 counts[i]>0 的牌种
    if 无:  若存在对子候选 → 产出 (sets, pair)     // 全部用完
    试刻子: counts[i]>=3 → counts[i]-=3, recurse, 回滚
    试顺子: suit 数牌 且 i,i+1,i+2 同门 → 各 -1, recurse, 回滚
剪枝: 只剩对子/刻子可能时直接收尾; 34 种上限, 实测单手 ≤ 15 种拆法, µs 级
```

七对/国士不进拆牌枚举，`Hand.isSevenPairs()/isThirteenOrphans()` 单独判。
计番时对**每种拆法**跑全表检测器取最高分（§6.2）；和牌判定 = 拆法存在性。

## 5. 向听与进张（AI 的地基）

```java
// mahjong/Shanten.java
int shanten(int[] hand, int meldCount)     // 三路取最小:
    // 标准: 递归抽"面子/搭子/对子"块, 公式
    //   shanten = (4 - meldCount - 面子) * 2 - min(搭子+对子, 剩余配额) - 有将?
    //   递归实现: 按 34 种顺序, 每种试 刻/顺/对/搭(两面/边坎/嵌), 带备忘录
    // 七对: 6 - 对子数 + max(0, 6 - 种数)
    // 国士: 13 - 幺九种数 - (幺九中有对 ? 1 : 0)
int ukeire(int[] hand, int meldCount)      // 进张权重:
    for t in 0..33: if counts[t] < 4:
        remaining = 4 - counts[t] - 他家可见(counts[t])   // AI 视角: 河+副露+自家
        if shanten(hand + t) < shanten(hand):  sum += remaining
```

向听 = 0 即听牌。`ukeire` 供中级以上 AI 选打出张（同向听比进张）与鸣牌评估。
性能：单手向听 < 50µs，AI 每手枚举 14 张候选 × 34 种进张 ≈ 万次调用，毫秒级。

## 6. 计番引擎

### 6.1 FanRule 结构

```java
// mahjong/fan/FanRule.java
record FanRule(String id, int points, Detector detect, Set<String> implies) {
    interface Detector { boolean holds(WinContext ctx, Decomposition dec); }
}
// FanScorer.score(ctx):
//   1. decompose(暗张) → 拆法列表（+ 七对/国士 虚拟拆法）
//   2. 每拆法: 全表 detect → 命中集合 hit
//   3. 排除: hit 按 points 降序遍历, 保留 r 则移除 r.implies 及其传递闭包
//   4. 取 (total 降序, 番数多降序, id 字典序) 最高的拆法
//   5. 追加上下文番: 自摸/妙手回春/海底捞月/杠上开花/抢杠/门前清…（detect 读 ctx）
```

排除表 = 官方"不重复计番"表的照抄；`implies` 传递闭包在规则加载时算好缓存。

### 6.2 ★P1 核心番明细（M1 首发 ~28 条，覆盖实战 ~95%）

条件里的"副露"含明杠/暗杠/加杠；暗刻不含被抢杠形成者。

| 番 | 分 | 条件 | 关键排除（示意，全表以规则书为准） |
|---|---|---|---|
| 大四喜 | 88 | 4 风刻 + 风对 | 小四喜、三风刻、碰碰和、圈风刻、门风刻 |
| 大三元 | 88 | 3 箭刻（对不要求箭） | 小三元、箭刻×3 |
| 绿一色 | 88 | 全张 ∈ {23468索, 468万, 發}（张集以规则书为准） | 碰碰和(若全刻)、无字(若无發) |
| 九莲宝灯 | 88 | 同门 1112345678999 + 任意该门张，全 concealed | 清一色、清龙、无字、门前清(口径) |
| 四杠 | 88 | 4 杠 + 对 | 三杠、碰碰和、单钓 |
| 国士无双 | 88 | 13 幺九种 + 其中一张成对 | 五门齐?、不求人?、幺九刻? |
| 清老头 | 88 | 14 张全幺九（与老头边界见规则书） | 老头、碰碰和 |
| 四暗刻 | 64 | 4 暗刻 | 碰碰和、三暗刻、双暗刻、门前清(口径) |
| 小四喜 | 64 | 3 风刻 + 风对 | 三风刻、圈风刻、门风刻 |
| 小三元 | 64 | 2 箭刻 + 箭对 | 箭刻×2 |
| 字一色 | 64 | 全字牌 | 碰碰和、老头、混老头、全带幺 |
| 清一色 | 24 | 全同门无数牌?（全同门无字） | 无字 |
| 七对 | 24 | 7 对 | 单钓、门前清(口径)、无字(若全数) |
| 全大 / 全中 / 全小 | 24 | 全张 789 / 456 / 123 | 平和(全中口径)、无字(全大? 否, 无字照计) |
| 全双刻 | 24 | 4 刻皆 2468 + 偶数对 | 碰碰和、双同刻 |
| 全求人 | 24 | 4 副露皆鸣(明杠可, 暗杠破) + 单钓点和 | 单钓 |
| 清龙 | 16 | 同门 123+456+789 | 连六、老少副(口径) |
| 老头 / 混老头 | 16 | 每副露+对皆幺九（边界以规则书为准） | 碰碰和、全带幺 |
| 三风刻 | 12 | 3 风刻（对非风） | 圈风刻、门风刻 |
| 三暗刻 | 12 | 3 暗刻 | 双暗刻 |
| 全带五 | 12 | 每副露+对含 5 | 平和? |
| 花龙 | 8 | 123/456/789 分三门 | 连六 |
| 杠上开花 | 8 | 杠后补牌自摸和 | 自摸(口径) |
| 碰碰和 | 6 | 4 刻子 | — |
| 混一色 | 6 | 一门 + 字 | 无字 |
| 平和 | 2 | 4 顺 + 数对 | 无字(口径) |
| 门前清 | 2 | 无副露（点和/自摸口径见规则书） | — |
| 圈风刻 / 门风刻 | 2 | 东刻 / 自风刻 | — |
| 箭刻 | 2 | 中發白刻 | — |
| 双暗刻 | 2 | 2 暗刻 | — |
| 暗杠 | 2 | 暗杠（每杠计） | — |
| 自摸 | 1 | 自摸和 | — |
| 妙手回春 | 1 | 摸墙头第 1 张自摸和 | 自摸(口径) |
| 海底捞月 | 1 | 墙尾最后一张和（自摸/点和口径见规则书） | 自摸(口径) |
| 抢杠 | 1 | 抢杠和 | — |
| 无字 | 1 | 全无数牌?→ 全无数牌 = 全字? 否：**无任何字牌**? 反了——无字 = 不含字牌 | 清一色等已排 |
| 幺九刻 | 1 | 1/9 刻（字牌刻归风/箭刻系） | — |
| 一般高 | 1 | 同门两同顺 | — |
| 喜相逢 | 1 | 两同顺分属两门 | — |
| 连六 | 1 | 同门 123+456 或 456+789 | — |
| 边张 | 1 | 和边张（12 和 3 / 89 和 7） | — |
| 坎张 | 1 | 和嵌张 | — |
| 单钓将 | 1 | 单钓将和 | — |
| 四归一 | 4 | 同种 4 张全在自己 hand 内成面子/对（每计 1 次? 口径） | — |
| 双同刻 | 4 | 两同数刻分属两门 | — |

> 表里"口径"字样 = §12 旋钮表的条目。M1 实现顺序：88/64 档全上（检测器简单），
> 24 档全上，16/12/8 档上★常用，6/4/2/1 档全上（都是小检测器）。
> 48/32 档（连七对、一色四步高系、三杠等，条目少）随 M2 全表补齐。

### 6.3 8 番门槛的落点

门槛不是终局才查，是**三处入口**共用 `FanScorer`：

1. `canTsumo`（自摸，含杠上开花路径）；
2. `claimOptions` 的 WIN（点和）；
3. `robWindow`（抢杠）。

不够番 = 选项里根本没有 WIN（AI 不会"放弃和牌"，人类按钮不亮）。
终局 `settle` 复核一次（防重演漂移）。性能：拆牌+全表 ≈ 几十 µs，
每巡最多 4 家 × 1 次，无压力。
## 7. 结算

### 7.1 算分表

设 F = 总番（计番和 + 花，M1 无花），F ≥ 8：

| 情形 | 收支 |
|---|---|
| 点和（放炮家 D，闲家 W1 W2） | D → F；W1 → F−8；W2 → F−8（和家净收 3F−16） |
| 自摸 | 三家各 → F−8（和家净收 3F−24） |
| 荒牌 | 无和分；杠分照旧 |

例：南家和 48 番点和 → 东 −48、西 −40、北 −40，南 +128。

### 7.2 杠分（即时结算，与和牌无关，荒牌也生效）

| 杠 | 支付 |
|---|---|
| 明杠 / 加杠 | 其余三家各付 1 |
| 暗杠 | 其余三家各付 2 |

被抢的杠：杠分照付（杠已成立）；抢杠和按点和算分（放炮家 = 杠家）。
终局卡片底部列四家收支（番分 ± 杠分合并）。

### 7.3 Profile

```
和家 == 座0(人类) → recordResult(BLACK)     人类胜
荒牌              → recordResult(null)      和局
其余家            → recordResult(WHITE)     人类负
```

`humanWinRate()` 供高级 AI 防守权重（概设 §8.3）。

## 8. AI 详设

### 8.1 MahjongView（信息视图，防老千）

```java
record MahjongView(
    int[] hand,            // 自家手牌
    List<Meld> ownMelds,   // 自家副露（明）
    List<Meld> visibleMelds,   // 他家副露（牌面公开）
    List<Tile>[] rivers,   // 四家牌河
    int seat, int seatWind, int prevailingWind,
    int wallRemaining,
    Tile lastDiscard, int lastDiscardSeat)   // 鸣牌决策时非空
// 面板从引擎组装；引擎不暴露墙内容与他人手牌给 AI。
```

### 8.2 出牌决策（三档共用骨架）

```
decideDiscard(view):
    cands = 手中 14 张（摸牌后）
    for t in cands:
        s = shanten(hand − t)
        u = ukeire(hand − t)          // 进张权重
        score = (s, −u, 牌效分(t))     // 字典序
    初级: 牌效分主导（孤张/幺九优先），15% 随机抖动
    中级: (s, −u) 主导，牌效分兜底
    高级: (s, −u) + 终盘(墙<20)防守项:
          t 的河里现存张数多 → 相对安全 → 加分（生张降权）
          humanWinRate 高 → 防守系数上调
```

牌效分表（初级用，也是平票兜底）：中张 5 > 4/6 > 3/7 > 2/8 > 1/9；
对子/搭子按向听公式自然体现；字牌孤张最后打。

### 8.3 鸣牌决策

```
decideClaim(view, t, options):
    if WIN in options: return WIN          // 三档都不放弃和牌（M2 可加"弃和"）
    if KONG_OPEN: 评估杠:
        after = shanten(hand − 3t)（杠后必出一张, 取最优）
        初级: 50% 跟;  中级: after < before 才杠;  高级: (after, −ukeire, 番期望) 三元组
    if PON: 评估碰:
        初级: 30% 跟;  中级: 碰后向听严格下降才碰;
        高级: 碰后 (向听, 进张) 不劣于不碰, 且不清色/番期望损失 → 碰
    else PASS
```

**番期望**（高级）：手牌按门分布估"清一色/混一色/碰碰和"期望番，
碰掉数牌搭子保一色时允许向听 +1 换番期望——这条是"会看牌"和"只会算向听"
AI 的分水岭。

### 8.4 时序

```
人类出牌 → engine.discard → resolveClaims 收集选项
  → AI 家选项非空: Timer 450ms → MahjongAi.decideClaim → apply
  → 轮到 AI 行动: Timer 450ms → beginTurn → canTsumo? → decideDiscard → discard
单线程 EDT，无锁无后台线程；每步 repaint。
```

## 9. UI 规格（MahjongPanel）

### 9.1 画布与坐标

`MahjongGame`: boardRows=13, boardCols=17；`MahjongPanel.cellSize()=56`
→ 设计画布 **996 × 772**（BoardFit 等比缩放照旧）。面板覆写 `paintComponent`：
木纹背景（BoardPanel 原样）→ 绿色绒面圆角矩形（内嵌 20px）→ 牌桌元素 →
状态条/回大厅按钮（宿主件原样）→ 覆盖层（难度选择/终局卡片）。

座位映射（逆时针 = 右下上手）：

```
 座3 北 = 左        座2 西 = 上        座1 南 = 右
 座0 东 = 下（人类/庄）
```

### 9.2 布局分区（设计坐标）

| 区域 | 位置 | 规格 |
|---|---|---|
| 人类手牌 | 底边居中，y = 772−118 | 牌 52×72，间距 2；摸牌右移半格 + 8px 空隙 |
| 人类副露 | 手牌右端上方，y = 772−118−58 | 牌 36×50 横排，杠露 3 张+侧 1 张 |
| 人类牌河 | 手牌上方 3 行 | 小牌 30×42，每行 12 张，x 居中 |
| 三家牌背 | 上/左/右边缘 | 牌背 30×42 横/竖排 + 副露亮开 |
| 三家牌河 | 各自边缘内侧 2–3 行 | 小牌 30×42 |
| 中央信息台 | 画布正中 200×140 | 墙余数（大字）、场风/庄标记、最后一打高亮圈 |
| 鸣牌提示条 | 人类手牌上方 12px | 按钮：和 / 杠 / 碰 / 过（亮的才能点），键 1/2/3/4，P=过 |
| 状态条 | 左下（宿主件） | "第 12 巡 · 南打 5p · 你听 3-6p（进张 9）" |

### 9.3 TileSprite（ui 包，纯 Graphics2D）

```java
drawTile(g2, x, y, w, h, Tile t /*null=牌背*/, boolean selected, boolean dim)
```

- 牌背：绿面圆角 + 内高光；选中：上抬 8px + 金边；dim：和牌展示时非和张压暗；
- 牌面：象牙白 `#F7F3E8` 圆角 + 底边厚度阴影；
- **万**：上汉字数字（黑）+ 下"萬"（红）；
- **筒**：圆点阵，点位表 `PIN_SPOTS[9]`（1 大盘点、2 竖双、3 斜三、4 方四、
  5 梅花五、6 双三、7 斜三+方四、8 双四、9 三三），蓝/红/绿按传统配色；
- **索**：竹节条（竖短线 + 节头），点位表 `SOU_SPOTS[9]`，1 索画简笔雀；
- **字牌**：東(黑) 南(黑) 西(黑) 北(黑) 中(红) 發(绿) 白(蓝框空心)；
- 点位表 = 两个 `int[][]` 数据，实现时对照实物牌转录，截图单测兜底。

### 9.4 交互细则

| 动作 | 输入 |
|---|---|
| 选牌 | 点手牌（抬起）；点另一张 = 换选 |
| 出牌 | 再点已选张 / 点选另一张后…（v1：点两次确认，防误打） |
| 鸣牌 | 提示条按钮 或 键 1和/2杠/3碰/4过（P=过） |
| 摸牌高亮 | 刚摸的张金边闪一下（300ms Timer） |
| 听牌提示 | 向听=0 时常亮状态条进张（人类专属，AI 无此优待） |
| 悔棋 | F2 = 退到人类上次决策点再摸（§3） |
| 终局 | 卡片：标题"自摸/点和 · 南 · 48番"，中部番种明细两列小字，底部四家收支，按钮照旧（覆写 `cardRect()` 加高到 380） |

### 9.5 和牌展示

终局覆盖层先不弹卡片：牌桌亮出和家 14 张（自摸张侧放），1.2s 后弹结算卡片
（复用 `drawCard`/`drawButton`，`overTitle/overSub` 钩子返回番数摘要，
明细绘制在 `paintExtras` 里按 phase==OVER 分支画）。

## 10. 测试计划

```
src/test/java/org/ligson/chess/mahjong/
├── TileTest          编码/parse/token 往返; 幺九判定
├── HandTest          add/remove/distinct; 七对/国士判定
├── DecomposeTest     14 张牌例 → 拆法集合（含多拆法牌例: 1123456789999 等）
├── ShantenTest       ≥30 例: 标准/七对/国士/副露减项; ukeire 计数
├── FanRulesTest      每条番一牌例（牌 + 上下文 → 期望番集合）
│   └── ExclusionTest 排除表抽查: 大三元手 → 无箭刻; 四暗刻 → 无双暗刻/碰碰和…
├── EngineTest
│   ├── tokenRoundTrip   AI×3 自对弈 200 局 → tokens → restore → 状态哈希一致
│   ├── claimPriority    和>杠>碰; 两家碰取近者; 一炮一响取番高
│   ├── kongEdge         尾墙尽杠 → §2.4 张数不变量; 杠支付; 抢杠和
│   ├── wallGame         墙尽荒牌 → recordResult(null)
│   └── eightFanGate     5 番手和不了（选项里无 WIN）; 8 番整可和
├── UndoTest          F2 语义: 退到人类决策点; 同 seed 重摸同牌
└── AiRegression      三档 × 50 局: 不崩、所有和牌 ≥8 番、终局合法
```

UI 无头测试难，走人工清单：选难度→摸打→碰→杠→抢杠→荒牌→悔棋→存档→
F3 续玩→终局卡片→再来一局，14 项过一遍即可发版。

## 11. 类骨架汇总

```
mahjong/
├── Tile.java            record + 常量池 + parse/token
├── Hand.java            int[34] 值对象 + decompose 入口
├── Meld.java            record(Kind, seat, tile);  Kind{PON,KONG_OPEN,KONG_CLOSED,KONG_ADDED}
├── MahjongEngine.java   §2 全部;  implements GameEngine（名义方法见 §2.5）
├── WinContext.java      计番输入（含 wallRemaining、robbedKong 标记）
├── WinResult.java       record(List<FanHit> fans, int total, Map<Integer,Integer> payoffs)
├── Decomposition.java   record(List<Meld> sets, int pair, boolean sevenPairs, boolean orphans)
├── Shanten.java         静态方法集（§5）
├── MahjongAi.java       interface extends Ai { decideDiscard / decideClaim }
├── MahjongView.java     AI 信息视图（§8.1）
├── MahjongGame.java     Game 实现（id/label/tagline/尺寸/newEngine/newAi）
└── fan/
    ├── FanRule.java     record（§6.1）
    ├── FanScorer.java   score(ctx)（拆法 × 全表 × 排除）
    └── FanRules.java    81 条数据表（M1 先 28 条★）
ui/
├── MahjongPanel.java    GameHostPanel 子类（§9）
└── TileSprite.java      牌面绘制（点位表数据）
```

## 12. 旋钮表（v1 拍板 + 存疑核对项）

| # | 旋钮 | v1 拍板 | 备注 |
|---|---|---|---|
| 1 | 花牌 | 无（136 张） | M3 开关 |
| 2 | 庄 | 人类固定做东 | 轮庄/连庄 M3 |
| 3 | 打完八 | 不实现（庄直接摸第 1 张） | 位置级微调 |
| 4 | 一炮多响 | 否（番高者/近者） | 规则书有议 |
| 5 | 抢杠范围 | 明杠+加杠都可抢 | 规则书口径核对 |
| 6 | 无补牌杠 | 本轮不摸不打（§2.4） | 张数闭环推导 |
| 7 | 门前清×自摸 | 门前清 2 照计, 自摸 1 另计 | 规则书核对 |
| 8 | 杠上开花×自摸 | 杠上开花 8 不计自摸 | 规则书核对 |
| 9 | 海底捞月范围 | 墙尾最后一张（自摸/点和口径核对） | — |
| 10 | 老头 vs 清老头边界 | 清老头=14 张全幺九; 老头=每副露+对皆幺九 | 规则书核对 |
| 11 | 绿一色张集 | {23468索, 468万, 發} | 规则书例牌为准 |
| 12 | 幺九刻含字牌否 | 仅 1/9（字牌刻归风/箭系） | 规则书核对 |
| 13 | 四归一口径 | 每见 1 次计 1 番, 4 番封顶 | 规则书核对 |
| 14 | 8 番门槛 | 三入口共用 FanScorer（§6.3） | 无放宽开关 |
| 15 | AI 弃和 | 三档都能和必和 | M2 高级 AI 可加弃和 |

> 核对方法：M2 对着《中国麻将竞赛规则》过一遍本表 + FanRules 数据行，
> 每条改完跑 FanRulesTest 对应牌例。