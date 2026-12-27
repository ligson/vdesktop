<div align="center">

# 手谈 · ShouTan

**棋类对弈合集 · 与 AI 手谈**

纯 Java Swing 绘制，零运行时依赖，双击即玩的免安装原生应用。
当前收录：**五子棋** 15×15、**围棋** 19×19、**中国象棋** 与 **中国麻将**，各三档 AI，高级 AI 会随对局学习你的棋风、自动进化。
大厅随时切换棋种，离开时可保存进度，回来接着玩。

[![Release](https://img.shields.io/github/v/release/ligson/vdesktop?label=release)](https://github.com/ligson/vdesktop/releases)
![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![macOS](https://img.shields.io/badge/macOS-apple_silicon-black?logo=apple&logoColor=white)
![Windows](https://img.shields.io/badge/Windows-x64-0078D6?logo=windows&logoColor=white)
![Tests](https://img.shields.io/badge/tests-121%20passing-brightgreen)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

[下载](#下载) · [特性](#特性) · [高级 AI 进化](#高级-ai-的自动进化) · [构建](#构建与运行)

<img src="docs/screenshot.png" alt="手谈 · 棋类对弈合集" width="560">

</div>

---

## 下载

| 平台 | 安装包 | 说明 |
|------|--------|------|
| macOS (Apple Silicon) | [`手谈-<版本>.dmg`](https://github.com/ligson/vdesktop/releases/latest) | 未签名：首次打开若被 Gatekeeper 拦，**右键 → 打开** |
| Windows (x64) | [`手谈-<版本>.exe`](https://github.com/ligson/vdesktop/releases/latest) | 未签名：SmartScreen 提示时点 **仍要运行** |

两个包都内嵌 jlink 裁出的精简 JRE（约 48M），**用户机器上无需安装任何 JDK**。

## 特性

- 🎮 **即开即玩** — 双击原生应用即玩；源码跑也只要 `mvn compile exec:java`
- 🪟 **窗口随便拉** — 窗口可任意缩放，棋盘等比缩放居中铺满；「游戏」菜单收着悔棋 / 新开局 / 回大厅 / 难度
- 🏛️ **棋种大厅** — 启动即见大厅，每种棋留「新开局」「继续」两个入口
- 🔀 **对局中随时切换** — F3 回大厅换棋种；离开时询问 **保存进度 / 不保存 / 留下**，回来接着上次的棋局下
- 🧠 **每种棋三档 AI** — 初级会犯错、中级懂攻防、高级带搜索或蒙特卡洛演播，开局前自选
- 🧬 **高级 AI 自动进化** — 持久化学习你的落子习惯，针对"你这个人"越下越难打
- 🎨 **纯 Swing 手绘** — 不依赖任何第三方 UI 库，一个 jar 打天下
- ✅ **121 个测试** — 棋规引擎、AI 行为、UI 交互（含无头渲染回归）全部有测试兜底
- 📦 **免安装分发** — jlink + jpackage，macOS / Windows 双平台 CI 自动发版

## 操作

| 操作 | 说明 |
|------|------|
| 大厅 | 选棋种：「新开局」进难度选择层；「继续」恢复上次保存的进度 |
| 开局 | 在覆盖层点击选择 初级 / 中级 / 高级 |
| 鼠标左键 | 五子棋/围棋：落子（人类执黑先行）；象棋：点自己的棋子选中，再点目标点走子 |
| 终局 | 覆盖层点 **再来一局**（同难度重开）/ **换难度** |
| `R` / `Enter` | 终局后同难度再来一局 |
| `F1` | 回到难度选择层，换个难度重开 |
| `F2` | 悔棋（回退到人类该走的状态） |
| `F3` | 离开对局回大厅（进行中会询问是否保存进度） |
| `P` | 停一手（pass，仅围棋） |
| 右上角按钮 | 同 F3，回大厅 |
| 「游戏」菜单 | 悔棋 / 新开局·换难度 / 回大厅 / 难度单选（选了立即重开），与快捷键同效 |
| 窗口缩放 | 任意拉大缩小，棋盘与大厅等比缩放居中铺满 |

## 五子棋（15×15）

标准 15 路棋盘，黑先，横 / 竖 / 斜任意方向先连五者胜。

| 难度 | 策略 |
|------|------|
| **初级** | 进攻贪心：只看自己的棋形分（含随机扰动），从最高分里随机挑一个。会漏堵，适合新手 |
| **中级** | 成五 > 堵五 > 棋形评分（己方分 + 对方分 × 0.8），一步定胜负的即时评估 |
| **高级** | 中级评分 + 区域/轴向偏好修正 + 自适应防守权重 + **4 层 Negamax α-β 搜索** + 开局库，并读取进化档案 |

## 围棋（19×19）

19 路棋盘，中国规则：**提子**（无气整组拿掉）、**禁自杀**、**打劫**（劫点须先他处落子或 pass），
双方连续 pass 终局后按**数子法**计分（活子 + 同色围空，白贴目 7.5）。

| 难度 | 策略 |
|------|------|
| **初级** | 贪心提子（提不动就棋形分 + 噪声随机挑）。会漏挡 |
| **中级** | 提子 > **救打吃**（把挨打吃的己方棋块走活）> 棋形评分 |
| **高级** | 开局库 + 棋形排序前 18 候选 **蒙特卡洛随机演播**（每候选 40 局、限时 3 秒），并读取进化档案 |

界面上的辅助：最后一手红点标记、左下角提子计数、右下「停一手」按钮（对局中随时可点）。

## 中国象棋

9 列 10 行，人类执**红**先行。全规则：**马腿**、**象眼 + 不过河**、**士帅走九宫**、
**炮隔子吃**、**兵过河横走**、**将帅照面**（飞将）；**将死**与**困毙**都算输。

两段式走子：先点自己的棋子（金圈高亮 + 绿点标合法落点 / 红圈标可吃子），再点目标点；
点回原处取消，点自己另一枚棋子改选。

| 难度 | 策略 |
|------|------|
| **初级** | 贪吃 + 噪声池随机挑。会送吃 |
| **中级** | 子力 + 位置分，带**送吃保护**（落点被小子白吃就绕开） |
| **高级** | MVV-LVA 排序的 **3 层 α-β 搜索** + 开局库 + 区域偏好，并读取进化档案 |

界面上的辅助：楚河汉界 / 九宫斜线 / 炮位兵位角标、上一手起止角标、
选中子合法落点提示、状态条吃子计数（红/黑）、将军提示。

## 高级 AI 的自动进化

进化档案在 `~/.shoutan/` 下（纯文本 Properties，可手工查看、删除重置）：

- 五子棋：`gomoku-profile.properties`（旧版 `~/.gomoku/ai-profile.properties` 首次启动自动迁移）
- 围棋：`go-profile.properties`
- 象棋：`xiangqi-profile.properties`
- 进度：`sessions/<棋种>.session`（每个棋种至多一份，保存 / 恢复对局用）

每局结束自动保存，高级 AI 开局即加载——**你下的每一局都在微调它的评估函数**。

**记录什么**（来自每一局人类对局）：

- **区域偏好**：棋盘按 3×3 分成 9 个大区，统计你的落子分布——你爱在哪片区域作战
- **轴向偏好**（五子棋）：你的连子多走横 / 竖 / 哪个斜向——你的棋风方向
- **胜率**：你赢过几局——你有多强
- **开局库**：你的首手 + AI 的应招，出现 ≥2 次即入库

**怎么用**（高级 AI 每手评估时）：

- 候选点落在你偏好的区域 → 加区域加分（最多 +4000），抢你的地盘、压你的发展
- 对你偏好的轴向上的威胁放大评估（±30%），偏好的方向堵得更狠、攻得更准（五子棋）
- 你胜率高 → 防守权重上调（0.6 ~ 1.1），你越强它守得越稳
- 你下出记录过开局库的首手 → 直接按库应招

## AI 评分基础（五子棋）

棋形分按「连子数 + 两端是否被堵」查表：

```
连五(1000万) > 活四(100万) > 冲四(10万) > 活三(5万) > 眠三(5000) > 活二(2000) > …
```

候选点 = 已有棋子周围 2 格内的空点（围棋额外剔除己方真眼）。

## 构建与运行

```bash
mvn compile exec:java        # 直接运行
mvn test                     # 121 个测试
./scripts/package-app.sh     # 打包 -> target/dist/手谈.app（本机双击即玩）
./scripts/package-app.sh dmg # 打包 -> target/dist/手谈-<版本>.dmg
```

原理：`jlink` 从 JDK 裁出只含 `java.base + java.desktop` 的精简运行时
（strip + zip-9 压缩后约 48M），`jpackage` 用一个**原生启动器**把它和 jar
一起打成 `.app` / `.dmg` / `.exe`。jpackage 不交叉编译，发版由 CI 双平台各打各的。

## 声音配置

应用自带轻量的默认背景循环和落子音效，不需要额外安装音频库。声音文件是可选的，放进
`src/main/resources/audio/` 后会优先使用同名 WAV，缺少的文件继续使用内置合成音。

```text
audio/gomoku/background.wav       五子棋背景音
audio/go/background.wav           围棋背景音
audio/xiangqi/background.wav      象棋背景音
audio/mahjong/background.wav      麻将背景音
audio/mahjong/background-custom.wav  声音菜单里的自定义麻将背景音
audio/mahjong/tile-8s.wav         摸到八条时的录音（可选）
audio/mahjong/discard-8s.wav      打出八条时的录音（可选）
```

麻将牌文件名使用 `1m..9m`、`1p..9p`、`1s..9s`、`E/S/W/N/Z/F/B`。项目已内置 34 种中文牌名 WAV，
例如 `discard-8s.wav` 就是打出八条时播放的“八条”录音。录音建议使用单声道 WAV 文件，用户也可以替换这些文件。

声音菜单可以单独关闭音效或背景音，也可以在柔和、古典、自定义录音之间切换。临时关闭声音可在启动时加入
`-Dshoutan.sound.muted=true`，只关闭背景音乐可使用 `-Dshoutan.sound.music.muted=true`。

## 项目结构

棋种之间零耦合：每种棋 = 一个引擎 + 一个 AI + 一个 Game 描述 + 一个面板，
在 `App` 里注册一行即进大厅。

```
src/main/java/org/ligson/chess/
├── Main.java                 # 入口：组装档案 / 进度 / 大厅，创建 JFrame
├── model/                    # 与棋种无关的基础类型
│   ├── Stone.java            # 棋子 (record: 颜色 + 行列)
│   ├── StoneColor.java       # 黑白枚举
│   └── Axis.java             # 四个轴向（横/竖/两斜）
├── core/                     # 棋种 SPI —— 加新棋种只依赖这层
│   ├── Game.java             # 棋种描述：id / 名称 / 棋盘路数 / 星位 / 引擎与 AI 工厂
│   ├── GameEngine.java       # 引擎契约：落子 / 悔棋 / 历史 / 恢复 / 终局
│   ├── Ai.java               # AI 契约：nextMove 只选点不落子
│   ├── AiLevel.java          # 难度枚举：初级/中级/高级
│   ├── Profile.java          # 进化档案：区域/轴向/胜率/开局库，持久化
│   ├── SessionStore.java     # 进度存取：<目录>/<棋种>.session
│   └── SavedSession.java     # 已保存对局：棋种 / 难度 / 落子序列 / 时间
├── gomoku/                   # 五子棋
│   ├── GomokuEngine.java     # 15×15，连五判定
│   ├── GomokuAi.java         # 贪心 / 即时评分 / 搜索+进化
│   ├── Search.java           # Negamax + α-β（4 层，节点上限 8 万）
│   └── GomokuGame.java       # Game 实现
├── go/                       # 围棋
│   ├── GoEngine.java         # 19×19：提子 / 禁自杀 / 打劫 / pass / 中国规则数子
│   ├── GoAi.java             # 贪心提子 / 救打吃 / 蒙特卡洛演播
│   └── GoGame.java           # Game 实现
├── xiangqi/                  # 中国象棋
│   ├── XiangqiEngine.java    # 9×10 全规则：马腿/象眼/士宫/炮架/飞将/将死困毙
│   ├── XiangqiAi.java        # 贪吃 / 送吃保护 / 3 层 α-β + 开局库
│   └── XiangqiGame.java      # Game 实现
└── ui/
    ├── App.java              # CardLayout 容器：大厅 + 各棋种面板，切换与进度询问 + 菜单栏
    ├── BoardFit.java         # 设计坐标 <-> 组件坐标等比缩放（窗口拉多大棋盘铺多大）
    ├── LobbyPanel.java       # 棋种大厅：每棋种 新开局 / 继续 + 战绩
    ├── BoardPanel.java       # 棋盘基类：网格 / 星位 / 坐标 / 棋子 / 覆盖层绘制
    ├── GameHostPanel.java    # 对局面板基类：难度选择层 → 对局 → 终局层 + 按键路由
    ├── GomokuPanel.java      # 五子棋面板：落子 / 连五胜负
    ├── GoPanel.java          # 围棋面板：落子 / 提子 / 劫点 / pass / 数子终局
    ├── XiangqiPanel.java     # 象棋面板：两段式走子 / 楚河汉界 / 棋子刻字 / 将死终局
    ├── SavePrompt.java       # 离开询问接口（测试可注入）
    └── JOptionPaneSavePrompt.java  # 默认三选一对话框
```

**加一种新棋**：实现 `Game` + `GameEngine` + `Ai`，继承 `BoardPanel` 写个面板，
`App.panelFor` 加一行、`Main` 注册一个 `Game` 实例——大厅自动出现新卡片。

## 发版

推 `v*` tag 触发 [release.yml](.github/workflows/release.yml)：macOS / Windows
并行 jpackage，产物上传 [GitHub Releases](https://github.com/ligson/vdesktop/releases)，
Release 说明正文自动取自 [CHANGELOG.md](CHANGELOG.md) 对应版本段落。
完整流程见 [doc/release.md](doc/release.md)。

## License

[MIT](LICENSE) © ligson
