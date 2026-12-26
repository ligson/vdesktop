# 手谈 · 中国麻将（国标 · 不能吃）设计方案

> 第四种棋。挂进现有壳：`Game` + `GameEngine` + `Ai` + `GameHostPanel` 子类，
> 大厅卡片、难度层、会话存档、悔棋、回大厅、菜单全部照旧复用。
> 规则口径：**国标麻将（MCR）计番 + 四人 + 不能吃**（吃张只能自摸形成）。
>
> 实现级详设（状态机伪码、token 文法、计番/排除表、AI/UI 规格、测试清单、
> 旋钮表）见姊妹篇 `mahjong-detail.md`。

---

## 1. 规则口径（定死的部分）

| 项 | 口径 | 说明 |
|---|---|---|
| 牌张 | 136 张 | 万/筒/索 1–9 ×4 = 108，风牌 4 ×4 = 16，箭牌 3 ×4 = 12。**不带花牌**（花牌 +8 张留作 M3 开关，见 §10） |
| 人数 | 4 家 | 人类 1 + AI 3。座位按风：东(人类/庄) → 南 → 西 → 北，逆时针 |
| 庄 | 人类固定做庄（东） | 每局一手，终局卡片"再来一局"重开新种子；连庄/轮庄留扩展 |
| 起牌 | 13 ×4，庄先摸牌打出一张开牌 | 不实现"打完八"细节（对 AI 对家无差别，纯位置微调） |
| 吃 | **无** | 人类和 AI 都不能吃；顺子只能自己摸出来 |
| 鸣牌 | 碰、明杠、暗杠、加杠 | 优先级：点和 > 杠 > 碰；同级唯一（无吃后不存在两同级抢一家） |
| 杠后补牌 | 从牌墙**尾**摸 | 尾牌摸完（尾墙尽）不再补 |
| 抢杠 | 可以 | 加杠被和 → 抢杠和，算番；和了方从杠家吃番 |
| 和牌型 | 标准 4 面子+1 对、七对、国士无双（十三幺含一对） | 国士的 14 张 = 13 种幺九牌 + 其中任一张成对 |
| 8 番起和 | 有 | 总番（不含花）< 8 不能和（鸡和不能和）；和牌瞬间由计番引擎把关 |
| 荒牌 | 牌墙摸完、最后一打无人能鸣 → 荒牌流局 | 记和局（Profile 有 draws） |
| 弃牌和 | 无振听 | 国标没有振听/一炮多响，规则大幅简化 |
| 结算 | 国标算分 | 见 §6.4 |

## 2. 流程状态机

```
开局: 洗墙(种子) → 砌墙 → 各发 13 张 → 庄(东=人类)摸第 14 张
┌─> 摸牌 ──> [自摸和? 暗杠? 加杠?] ──> 出牌
│                                        │
│         ┌── 无人鸣 ────────────────────┤
│         │                              v
├─────────┘        鸣牌窗口: 其余三家按 和 > 杠 > 碰 优先级应鸣
│                        │
│   碰/明杠 ──> 鸣家出牌 ─┤
│   点和   ──> 结算       │
└────────────────────────┘
牌墙尽 → 最后一打无人鸣 → 荒牌
```

关键点：**没有独立的"摸牌"事件**——每个家轮到自己就从当前墙头摸，
引擎里 `draw()` 是 `beginTurn()` 的一部分。牌河按家分区，牌墙计数居中显示。

## 3. 接到现有壳上

### 3.1 挂载点（照抄象棋的做法）

| 文件 | 改动 |
|---|---|
| `mahjong/MahjongGame.java` | 新 `Game` 实现：id `mahjong`，label `中国麻将`，tagline `一三六张 · 国标计番 · 不能吃`；`boardRows()=13, boardCols()=17`（只为撑面板画布尺寸，面板不画网格）；`starPoints()` 返回空；`humanSide()` = "人类坐庄做东" |
| `ui/MahjongPanel.java` | `GameHostPanel` 子类，完全自绘（覆写 `paintComponent`，不走 `paintBoardBase` 网格） |
| `App.panelFor` | `case "mahjong" -> new MahjongPanel(this, store, profile);` |
| `Main` | `profiles.put("mahjong", new Profile(home.resolve("mahjong-profile.properties")))`，游戏列表加 `new MahjongGame()` |

### 3.2 GameEngine 接口适配

麻将引擎实现 `GameEngine`，但大部分棋盘查询方法是"名义实现"：

```java
size()        -> 34        // 牌种数，仅占位
inBounds / stoneAt / isEmpty -> 恒 false/null（面板不画网格，没人调）
currentTurn() -> 当前行动家是座 0(人类) 返 BLACK，否则 WHITE
                // 只为宿主的悔棋循环和状态文案服务
moveCount()   -> 事件数（>0 才允许存档询问，沿用宿主逻辑）
isOver()      -> 和了 / 荒牌
undoStep()    -> 弹掉最后一个事件，重演
historyTokens / restore -> token 序列（§7）
```

宿主的 `undo()` 循环 `while (currentTurn() != HUMAN) undoStep()` 对四人麻将
不够用（要退到"人类上一次决策点"），`MahjongPanel` **覆写 `undo()`**：
弹到"轮到人类摸牌"再多弹一步（把那次摸牌也退掉，重摸——种子相同，重玩同一手）。

### 3.3 Ai 接口适配

`Ai.nextMove` 返回 `Stone`，装不下麻将动作。新增：

```java
mahjong/MahjongAi.java:
    public interface MahjongAi extends Ai {          // Ai 是超集，nextMove 恒抛 UnsupportedOperation
        /** 出牌决策：view 是只含该 AI 可见信息的局面（§8.2）。 */
        Tile decideDiscard(MahjongView view);
        /** 鸣牌决策（他家刚打出一张）：和? 杠? 碰? 过? */
        Claim decideClaim(MahjongView view, Tile discard, List<Meld> claimable);
    }
```

`MahjongGame.newAi()` 返回 `MahjongAi`；面板持有它，落子由面板统一做——
和"AI 只选不落、UI 宿主落子"的既有约定一致。

### 3.4 其他复用件

- **难度层 / 终局卡片 / 回大厅按钮 / F1–F3、R、Enter**：`GameHostPanel` 原样；
- **存档**：`SavedSession(id, level, tokens, ts)` 原样，token 里自带洗牌种子；
- **画像**：终局 `recordResult(人类和 ? BLACK : AI)`，荒牌 `recordResult(null)`；
  高级 AI 用 `humanWinRate()` 调攻防权重（见 §8）；
- **P 键**：麻将里映射成"鸣牌窗口弃权"（`supportsPass() = true`，仅当鸣牌提示亮着时有效）。

---

## 4. 数据模型

### 4.1 牌：34 种 int 编码

```java
mahjong/Tile.java:
    // 0..8 万1-9 | 9..17 筒1-9 | 18..26 索1-9 | 27..30 東南西北 | 31 中 32 發 33 白
    record Tile(int id)  // 静态工厂 Tile.m(int r), Tile.p, Tile.s, Tile.honor
    suit(id) -> M/P/S/WIND/DRAGON;  rank(id) -> 1..9（字牌 0）
    // 显示名: "5m"/"9p"/"1s"/"E"/"Z(中)"/"F(發)"/"B(白)"  —— token 用这套字母
```

手牌 = `int[34]` 计数数组（`Hand` 值对象），排序/比较/逐张遍历都靠它。

### 4.2 副露

```java
mahjong/Meld.java:
    enum Kind { PON, KONG_OPEN, KONG_CLOSED, KONG_ADDED }
    record Meld(Kind kind, int seat, int tile)   // 杠的第四张来源在重演时复算
```

### 4.3 和牌上下文（计番的输入）

```java
mahjong/WinContext.java:
    record WinContext(
        int[] hand,          // 含和牌张的 14 张计数（不含副露）
        List<Meld> melds,    // 副露（含被抢的杠归属）
        int winnerSeat,
        boolean selfDrawn,
        Tile winTile,
        int prevailingWind,  // 场风（永远东）
        int seatWind,        // 和牌家的风（庄=东…）
        int wallRemaining)   // 牌墙剩张（杠上开花/海底等判据）
```

---

## 5. MahjongEngine

```java
mahjong/MahjongEngine.java   // implements GameEngine

状态:
    int[]  wall          // 136 张的有序数组（种子洗牌）
    int    wallTop        // 墙头指针（正序摸）
    int    wallTail       // 墙尾指针（杠补牌逆序摸）
    int[]  hands[4]       // 四家手牌计数
    List<Meld> melds[4]
    List<Tile> rivers[4]  // 四家牌河
    int    turnSeat       // 当前行动家
    int    dealerSeat     // 庄（永远 0）
    Phase  phase          // DRAW / DISCARD / CLAIM
    Tile   lastDiscard    // 待鸣张
    WinResult result      // 终局：番型明细 + 算分
    List<Event> events    // token 真相来源（§7）

公开动作（全部产生 Event）:
    beginTurn()            // 摸一张；返回摸到的牌（UI 高亮"摸牌"）
    discard(Tile)          // 打一张 → 进 CLAIM
    claimOptions(seat)     // 该家对 lastDiscard 能做什么：和/杠/碰（无吃）
    applyClaim(seat, Claim) // 和(含抢杠) / 明杠 / 暗杠 / 加杠 / 碰
    settle()               // 计番 + 算分，落 result，isOver = true
```

**驱动方式**：单线程 EDT 事件循环，没有后台线程。
人类点牌 → 引擎动作 → 下一个行动家是 AI 就 `javax.swing.Timer`（~450ms，
留一口气）调 `MahjongAi` → 再回人类。所有 AI 决策经同一个 `applyClaim/discard`
入口，历史天然一致。

**重演/悔棋**：`restore(tokens)` 重洗 + 逐步重放 Event；`undoStep` 弹一个
Event 后整体重建（Go 引擎同款"历史是唯一真相"）。计番是确定性的（同种子同
手牌同分），重演后终局判定不会漂移。

---

## 6. 计番引擎（核心难点）

### 6.1 面子拆解

和牌判定 = 枚举 14 张（含副露外的 Concealed 部分）的全部拆法：
递归"取最小牌 → 试刻子/试顺子/试对"，34 种上限十几种拆法，全枚举后
**每种拆法 × 全部番种检测器**取总分最高者（并列时：番数多者优先，再按番种名序，
保证确定性）。七对、国士单独判。

### 6.2 番种检测器（数据驱动）

```java
mahjong/fan/FanRule.java:
    record FanRule(
        String id,            // "大三元"
        int points,           // 88
        Detector detect,      // (WinContext, Decomposition) -> 是否成立
        Set<String> implies)  // 不重复计算：命中它就不计这些（传递闭包）

mahjong/fan/FanScorer.java:
    List<FanResult> score(WinContext ctx)   // 全表 81 条 + 排除表
```

排除表是国标的灵魂（大三元不计三箭刻/双箭刻/圈风刻门风刻……），
`implies` 集合按官方不重复原则表逐条抄录，每条番配单测（示例牌 + 期望番数）。

### 6.3 81 番清单（实现对照表，分值以《中国麻将竞赛规则》为准）

实现时 `FanRules.java` 就是这张表照抄成数据；下列为分组速览（★ = M1 首发核心，
覆盖实战 ~95% 的和牌）：

| 番级 | 番种 |
|---|---|
| 88 | ★大四喜 ★大三元 ★绿一色 ★九莲宝灯 ★四杠 ★国士无双 ★清老头 |
| 64 | ★四暗刻 ★小四喜 ★小三元 ★字一色 |
| 48 | 连七对、清老头系边角（以规则书为准） |
| 32 | 一色四双高系（以规则书为准） |
| 24 | ★清一色 ★七对 ★全大 ★全中 ★全小 ★全双刻 ★全求人 |
| 16 | 混老头、全大带、全带五系、一色三龙系… |
| 12 | ★三风刻 ★三暗刻 全带五/全带四/全带幺 混一色系顺… |
| 8  | 花龙、推不倒、三色三龙、无障碍、双同刻、曲直龙… |
| 6  | ★碰碰和 ★混一色 全带幺?（按表）、双明杠?… |
| 4  | ★圈风刻 ★门风刻 双箭?… |
| 2  | ★平和 ★门前清 ★双暗刻 ★箭刻 边张/坎张/单骑?… |
| 1  | ★自摸 ★抢杠 ★无字 ★求钾? …（含各类 1 番） |

> 表中带"?"与未列全称的以规则书为准，抄表时逐条补全并配单测；
> 48/32 档番种少，M1 可以只带 ★ 项 + 6/4/2/1 档常用项，
> 其余在 M2 补齐（架构不变，加行即可）。

### 6.4 结算（国标算分）

设总番 F = 计番和（含花），F ≥ 8：

| 情形 | 支付 |
|---|---|
| 点和 | 放炮者付 F，其余两家各付 F−8 |
| 自摸 | 三家各付 F−8 |
| 杠（即时结算，与和牌无关） | 明杠/加杠：其余三家各付 1；暗杠：各付 2 |
| 花牌（M3） | 每花 1 番计入 F，但不参与 8 番起和门槛 |

终局卡片（覆写 `cardRect()` 加高）：标题"自摸 / 点和 · XX 番"，
中部番种明细（两列小字），底部收支（四家 ±分），按钮照旧"再来一局 / 换难度"。

---

## 7. 历史 token（存档 = 种子 + 动作流）

```
token[0]  "#<seed>"           洗牌种子（随机 long）
后续每事件一个 token:
    x<tile>          出牌（哪家 implicitly = 当前 turnSeat）
    d<tile>          自摸和
    r<seat>:<tile>   点和
    R<seat>:<tile>   抢杠和
    p<seat>          碰
    k<seat>:<tile>   明杠        K<seat>:<tile>  暗杠        a<seat>:<tile>  加杠
    H                荒牌流局
牌例子: 5m 9p 1s E S W N Z(中) F(發) B(白)
```

摸牌/杠上补牌不入 token（引擎按墙指针复算），`restore` 时重演全部事件。
注意：加杠被抢的场合，token 里 `a` 与 `R` 相邻，重演按同样顺序即可。

## 8. AI

### 8.1 向听数（一切的地基）

`mahjong/Shanten.java`：标准拆法（递归数搭子，4−m 公式）+ 七对 + 国士三路取最小。
34 种计数数组进、整数出。顺带提供：

- `ukeire(hand, discard?)`：打出/摸前枚举 34 种 × 剩余张数，算"几面听 / 进张权重"；
- 牌效评分表（1–9 孤张价值、对子/搭子权重）供中级以下 AI 兜底。

### 8.2 信息视图（防老千）

`MahjongView`：AI 只拿到——自家手牌+副露、四家牌河、四家副露数（明）、
场风/门风、牌墙剩数、他家刚打的张。**不碰引擎的墙和他家手牌**。

### 8.3 三档

| 档 | 出牌 | 鸣牌 |
|---|---|---|
| 初级 | 牌效表贪心（打孤张/幺九优先），带 15% 随机抖动 | 能自点和就自摸；碰/杠 30% 概率跟 |
| 中级 | 向听贪心：向听最小 → 进张数最大 → 牌效分兜底 | 碰/杠后向听严格下降才鸣；和就鸣 |
| 高级 | 向听 + **完整进张枚举**（含杠上变化），终盘（墙<20）加防守：河里没有的生张降权 | 鸣牌按 (向听, 进张, 期望番) 三元组评估——比如拆对子保清一色；`humanWinRate()` 高 → 防守权重上调 |

计番引擎对所有 AI 一视同仁：能自摸和时先 `FanScorer` 验 8 番门槛，
不够就当普通摸牌继续（引擎 `beginTurn` 后先问 `canWin`，不满足门槛返回 false）。

## 9. UI（MahjongPanel）

### 9.1 布局（设计坐标 ~996×772，BoardFit 等比缩放照旧）

```
┌────────────────────────────────────────────┐
│ [西·背牌+副露]   ┌──────────┐   [北·背牌+副露] │
│  牌河(2行小牌)   │ 墙:68     │   牌河           │
│                  │ 场风:东   │                  │
│ [南·背牌+副露]   │ 庄:东★   │   [鸣牌提示条]     │
│                  │ 最后一打✨ │   和/杠/碰/过      │
│  牌河(自家3行)    └──────────┘                  │
│  ┌──────────────────────────────────────┐   │
│  │ 自家手牌 13+摸牌(右移半格) + 副露 + 花牌 │   │
│  └──────────────────────────────────────┘   │
│  状态条: 第12巡 · 南家打 5m · 你听 3-6m        │
└────────────────────────────────────────────┘
```

- 人类手牌在底，摸到的张右移半格；点一下抬起（选中），再点一下打出；
  点另一张 = 换选并直接打出（移动端手感同理）；
- AI 三家：顶/左/右，牌背 + 副露亮开 + 牌河（小一号牌，2–3 行）；
- 牌河最后一打加高亮圈；鸣牌窗口在自家手牌上方弹提示条（和/杠/碰/过，P 键=过）；
- 听牌提示（状态条里）：人类向听=0 时列出进张（只有中级以上 AI 才藏这个，人类永远可见）。

### 9.2 牌面绘制（纯 Graphics2D，不加素材）

牌 = 圆角矩形（象牙白面 / 绿背），52×72：

- **万**：上汉字数字（黑）+ 下"萬"（红）；
- **筒**：圆点阵（1–9 按传统点位排布，蓝/红/绿配色按传统）；
- **索**：竹节条（1 索画一只雀），绿为主；
- **字牌**：東南西北（黑）/ 中（红）/ 發（绿）/ 白（蓝框空心）。

`TileSprite`（ui 包）：`drawTile(g2, x, y, w, h, Tile|FACE_DOWN, selected)`，
点位表是 9 个数组的事，无外部资源。

### 9.3 交互补充

- 键盘：F1/F2/F3/R/Enter 照旧；P = 鸣牌窗口弃权；空格 = 打出选中张（可选）；
- 人类鸣牌优先级由玩家自选（提示条上能几个都亮就都能点）；
- 荒牌/和局：终局卡片"流局 · 荒牌"，收支按杠分算。

## 10. 分期

| 期 | 内容 | 验收 |
|---|---|---|
| **M1 能打** | 引擎全流程（含无吃鸣牌/杠/抢杠/荒牌）、Shanten、核心番 ~25 条（★）、FanScorer + 8 番门槛、三档 AI、MahjongPanel 全流程、存档/悔棋、结算卡、大厅挂卡 | 自己打 20 局不崩；单测：拆牌/向听/每条核心番/重演往返 |
| **M2 全番** | 81 番全表 + 排除表对照规则书逐条核 | 随机 1000 手和牌回归测试对表 |
| **M3 锦上添花** | 花牌 8 张开关、轮庄/连庄、观战视角微调、动画（摸/打/鸣滑行） | — |

## 11. 文件清单

```
src/main/java/org/ligson/chess/
├── mahjong/
│   ├── MahjongGame.java        // Game 实现
│   ├── MahjongEngine.java      // 状态机 + token + 重演（implements GameEngine）
│   ├── Tile.java  Meld.java  WinContext.java  WinResult.java
│   ├── Shanten.java             // 向听/进张
│   ├── MahjongAi.java           // 接口
│   ├── MahjongView.java         // AI 信息视图
│   └── fan/
│       ├── FanRule.java  FanScorer.java  FanRules.java   // 81 番 = 数据表
└── ui/
    ├── MahjongPanel.java        // GameHostPanel 子类，自绘全流程
    └── TileSprite.java          // 牌面绘制

src/test/java/…/mahjong/
    ├── TileTest / ShantenTest / EngineTest（token 往返、无吃鸣牌、抢杠）
    └── fan/FanRulesTest         // 每条番一牌例
```

改动既有文件仅三处：`App.panelFor` 加一行、`Main` 注册画像+棋种、
（M1 末）大厅卡片文案随 `Game` 自描述自动出现。

## 12. 定夺记录（有异议的旋钮）

1. **无花牌 136 张**（vs 国标严格 144）：先跑通，花牌 M3 再开；
2. **人类固定做庄**（vs 轮庄）：宿主"每局一手"模型最顺；
3. **不实现打完八**：位置级微调，对局质量无感；
4. **8 番门槛从严**：不够番就不能和（含 AI），跟规则书一致，不做"放宽到 X 番"开关；
5. **清老头 88 / 老头 16 的边界**、48/32 档归属：抄规则书时逐条对（FanRule 是数据，改起来便宜）。