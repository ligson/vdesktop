<div align="center">

# 手谈 · ShouTan

**棋类对弈合集 · 与 AI 手谈**

纯 Java Swing 绘制，零运行时依赖，双击即玩的免安装原生应用。
当前收录：**五子棋**（三档 AI，高级 AI 会随对局学习你的棋风、自动进化）。

[![Release](https://img.shields.io/github/v/release/ligson/vdesktop?label=release)](https://github.com/ligson/vdesktop/releases)
![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![macOS](https://img.shields.io/badge/macOS-apple_silicon-black?logo=apple&logoColor=white)
![Windows](https://img.shields.io/badge/Windows-x64-0078D6?logo=windows&logoColor=white)
![Tests](https://img.shields.io/badge/tests-30%20passing-brightgreen)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

[下载](#下载) · [特性](#特性) · [高级 AI 进化](#高级-ai-的自动进化) · [构建](#构建与运行)

<img src="docs/screenshot.png" alt="手谈 · 五子棋" width="560">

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
- 🧠 **三档 AI** — 初级会犯错、中级懂攻防、高级带 4 层 α-β 搜索，每局开局前自选
- 🧬 **高级 AI 自动进化** — 持久化学习你的落子习惯，针对"你这个人"越下越难打
- 🎨 **纯 Swing 手绘** — 不依赖任何第三方 UI 库，一个 jar 打天下
- ✅ **30 个测试** — 棋型算法、AI 行为、UI 交互（含无头渲染回归）全部有测试兜底
- 📦 **免安装分发** — jlink + jpackage，macOS / Windows 双平台 CI 自动发版

## 操作

| 操作 | 说明 |
|------|------|
| 开局 | 在覆盖层点击选择 初级 / 中级 / 高级 |
| 鼠标左键 | 落子（人类执黑先行，电脑执白自动应招） |
| 终局 | 覆盖层点 **再来一局**（同难度重开）/ **换难度** |
| `R` / `Enter` | 终局后同难度再来一局 |
| `F1` | 回到难度选择层，换个难度重开 |
| `F2` | 悔棋（回退到人类该走的状态） |

## 难度

| 难度 | 策略 |
|------|------|
| **初级** | 进攻贪心：只看自己的棋形分（含少量随机扰动），从最高分里随机挑一个。会漏堵，但也会犯错，适合新手 |
| **中级** | 成五 > 堵五 > 棋形评分（己方分 + 对方分 × 0.8），一步定胜负的即时评估 |
| **高级** | 中级评分 + 区域/轴向偏好修正 + 自适应防守权重 + **4 层 Negamax α-β 搜索** + 开局库，并读取进化档案 |

## 高级 AI 的自动进化

进化档案存在 `~/.gomoku/ai-profile.properties`（纯文本 Properties，可手工查看、删除重置）。
每局结束自动保存，高级 AI 开局即加载——**你下的每一局都在微调它的评估函数**。

**记录什么**（来自每一局人类对局）：

- **区域偏好**：棋盘按 3×3 分成 9 个大区，统计你的落子分布——你爱在哪片区域作战
- **轴向偏好**：你的连子多走横 / 竖 / 哪个斜向——你的棋风方向
- **胜率**：你赢过几局——你有多强
- **开局库**：你的首手 + AI 的应招，出现 ≥2 次即入库

**怎么用**（高级 AI 每手评估时）：

- 候选点落在你偏好的区域 → 加区域加分（最多 +4000），抢你的地盘、压你的发展
- 对你偏好的轴向上的威胁放大评估（±30%），偏好的方向堵得更狠、攻得更准
- 你胜率高 → 防守权重上调（0.6 ~ 1.1），你越强它守得越稳
- 你下出记录过开局库的首手 → 直接按库应招

## AI 评分基础

棋形分按「连子数 + 两端是否被堵」查表：

```
连五(1000万) > 活四(100万) > 冲四(10万) > 活三(5万) > 眠三(5000) > 活二(2000) > …
```

候选点 = 已有棋子周围 2 格内的空点。

## 构建与运行

```bash
mvn compile exec:java        # 直接运行
mvn test                     # 30 个测试
./scripts/package-app.sh     # 打包 -> target/dist/手谈.app（本机双击即玩）
./scripts/package-app.sh dmg # 打包 -> target/dist/手谈-<版本>.dmg
```

原理：`jlink` 从 JDK 裁出只含 `java.base + java.desktop` 的精简运行时
（strip + zip-9 压缩后约 48M），`jpackage` 用一个**原生启动器**把它和 jar
一起打成 `.app` / `.dmg` / `.exe`。jpackage 不交叉编译，发版由 CI 双平台各打各的。

## 项目结构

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

## 发版

推 `v*` tag 触发 [release.yml](.github/workflows/release.yml)：macOS / Windows
并行 jpackage，产物上传 [GitHub Releases](https://github.com/ligson/vdesktop/releases)，
Release 说明正文自动取自 [CHANGELOG.md](CHANGELOG.md) 对应版本段落。
完整流程见 [doc/release.md](doc/release.md)。

## License

[MIT](LICENSE) © ligson