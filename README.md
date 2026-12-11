# Gomoku 五子棋（人机对战）

纯 Swing + JDK 21 的五子棋游戏：人类执黑先行，电脑执白。开局前选择 AI 难度
（初级 / 中级 / 高级），**高级 AI 会随对局自动进化**——记住你的下棋习惯并修正自己的评估。

## 运行

```bash
mvn compile exec:java        # 直接运行
# 或者
mvn package
java -jar target/gomoku-1.0.jar
```

## 打包成免安装的 App（用户无需装 JDK）

```bash
./scripts/package-app.sh          # -> target/dist/五子棋.app，双击即玩
./scripts/package-app.sh dmg      # -> target/dist/五子棋-1.0.dmg（32M，分发用）
```

原理：`jlink` 从 JDK 裁出只含 `java.base + java.desktop` 的精简运行时（strip + zip-9
压缩后约 48M），`jpackage` 用一个**原生 Mach-O/exe 启动器**把它和你的 jar 一起打成
`.app` / `.dmg`。用户机器上不需要任何 JDK。Windows 上跑同样的 jpackage 命令出
`.exe` / `.msi`（msi 需要装 WiX）。

注意：`.app` 是在哪台机器上打的就是哪个平台的（jpackage 不交叉编译）——
发 Windows 用户要在 Windows 上跑一遍这个脚本。

CI 发版：推 `v*` 标签触发 [release.yml](.github/workflows/release.yml)，
mac + Windows 自动打包上传 GitHub Release。流程见 [doc/release.md](doc/release.md)。

## 操作

| 操作 | 说明 |
|------|------|
| 开局 | 在覆盖层点击选择 初级 / 中级 / 高级 |
| 鼠标左键 | 落子（人类 = 黑棋，落子后电脑自动应招） |
| F1 | 回到难度选择层（换难度重开） |
| F2 | 悔棋（回退到人类该走的状态） |

## 难度

| 难度 | 策略 |
|------|------|
| 初级 | 进攻贪心：只看自己的棋形分（含少量随机扰动），从最高分里随机挑一个。会漏堵，但也会犯错，适合新手 |
| 中级 | 成五 > 堵五 > 棋形评分（己方分 + 对方分 × 0.8），一步定胜负的即时评估 |
| 高级 | 中级评分 + 区域/轴向偏好修正 + 自适应防守权重 + **4 层 Negamax α-β 搜索** + 开局库，并读取进化档案 |

## 高级 AI 的自动进化

档案存在 `~/.gomoku/ai-profile.properties`（Properties 文本，可手工查看/删除重置）。
每局结束自动保存，高级 AI 开局即加载。

**记录什么**（来自每一局人类对局）：

- **区域偏好**：棋盘按 3×3 分成 9 个大区，统计你的落子分布——你爱在哪片区域作战；
- **轴向偏好**：你的连子多走横 / 竖 / 哪个斜向——你的棋风方向；
- **胜率**：你赢过几局——你有多强；
- **开局库**：你的首手 + AI 的应招，出现 ≥2 次即入库。

**怎么用**（高级 AI 每手评估时）：

- 候选点落在你偏好的区域 → 加区域加分（最多 +4000），抢你的地盘、压你的发展；
- 对你偏好的轴向上的威胁放大评估（±30%），偏好的方向堵得更狠、攻得更准；
- 你胜率高 → 防守权重上调（0.6 ~ 1.1），你越强它守得越稳；
- 你下出记录过开局库的首手 → 直接按库应招。

也就是说：你下的每一局都在微调它的评估函数，它针对"你这个人"越来越难打。

## 测试

```bash
mvn test
```

- `BoardTest`：落子/悔棋/四方向五连判定
- `AiPlayerTest`：三个难度的行为（成五、堵冲四、开局库、AI 自对弈冒烟）
- `ProfileTest`：进化档案的记录 / 胜率 / 区域偏好 / 存取
- `GamePanelTest`：选择难度 → 点击落子 → AI 应招 → F1 重开的端到端（无头）测试

## 结构

```
src/main/java/org/ligson/chess/
├── Main.java            # 入口，创建 JFrame
├── model/
│   ├── Board.java       # 19x19 棋盘状态、落子历史、胜负判定
│   ├── Stone.java       # 棋子 (record: 颜色 + 行列)
│   ├── StoneColor.java  # 黑白枚举
│   └── Axis.java        # 四个轴向（横/竖/两斜）
├── ai/
│   ├── AiLevel.java     # 难度枚举：初级/中级/高级
│   ├── AiPlayer.java    # 三档 AI：贪心 / 即时评分 / 搜索+进化
│   ├── Search.java      # Negamax + α-β（4 层，节点上限 8 万）
│   └── Profile.java     # 进化档案：区域/轴向/胜率/开局库，持久化到 ~/.gomoku
└── ui/
    └── GamePanel.java   # Swing 绘制 + 难度选择层 + 鼠标/键盘交互
```

## AI 评分基础

棋形分按"连子数 + 两端是否被堵"查表：
连五(1000万) > 活四(100万) > 冲四(10万) > 活三(5万) > 眠三(5000) > 活二(2000) > …
候选点 = 已有棋子周围 2 格内的空点。