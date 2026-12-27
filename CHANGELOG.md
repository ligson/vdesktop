# Changelog

手谈（ShouTan）的所有 notable 变更都记录在这里。

格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## [1.1.3] - 2026-12-27

### Added
- **语音速度同步**：1×、1.5×、2×速度会同步调整麻将牌名语音和音效，避免语音落后于出牌。
- **跨棋种切换提示**：离开未结束的对局时，可选择保存进度、不保存离开或留在当前棋盘。
- 保存后可以切换麻将、象棋、围棋等棋种，再从大厅继续原来的对局。

## [1.1.2] - 2026-12-27

### Added
- **麻将多玩法选择**：默认使用“无吃无番推倒胡”，开局可选择三番、五番或八番起和，并可查看玩法说明。
- **麻将牌桌体验**：加入参考牌面图集、中文牌名发音、出牌音效、背景音效控制和出牌速度设置。
- **麻将流程提示**：补充和牌确认、听牌提示、杠后补牌、荒牌流局和终局操作按钮。

### Fixed
- 修正万、饼、条及风牌的牌面和语音映射，出牌语音与实际牌面保持一致。
- 修正和牌结构检查，支持标准牌型、七小对和国士无双的判断。
- 玩法选择会随对局存档恢复，避免继续游戏时规则丢失。

## [1.1.1] - 2026-12-12

菜单栏迎来**帮助**：检查更新 + 关于——从这版起，应用自己会去 GitHub 拿新版本。

### Added
- **「帮助」菜单栏**：
  - **检查更新…**：查 GitHub Releases 最新版，比当前新就提示；一键**下载并安装**
    ——进度可取消、半截文件即删，下完 Windows 自动拉起安装器 / macOS 打开安装镜像，
    还能「打开所在文件夹」；断网或限流时给**打开发布页**兜底
  - **关于手谈**：名称、副标题、当前版本、GitHub 发布页链接
- 版本号写进 jar manifest（`Implementation-Version`），关于与更新比对都读它；
  开发模式（未打包）显示 `dev`，且 `dev` 比任何版本号都新——开发机不会被更新打扰

### Fixed
- **Windows 安装器不再人间蒸发**（v1.1.0 后修复的提交，随本版打包生效）：
  安装器多出**目录选择页**，装完**开始菜单 + 桌面**都有 `shoutan` 入口，
  另加固定升级码——升级时旧版本自动卸载，不再越积越多

### Changed
- 测试 121 → **140**：新增版本号比较 / JSON 解析 / Releases 抓取与资产匹配 /
  帮助菜单动作的覆盖（更新链路零运行时依赖，JSON 解析器手写）

## [1.1.0] - 2026-12-12

大版本：从单一五子棋长成**棋类对弈合集**——大厅 + 围棋 + 中国象棋 + 可缩放窗口。

### Added
- **棋种大厅**：启动即见大厅，每种棋一张卡片（名字 / 一句话 / 战绩），
  「新开局」进难度选择层、「继续」恢复上次进度；对局中随时 `F3` / 右上角按钮
  回大厅换棋种，离开时询问 **保存进度 / 不保存 / 留下**，回来接着上次的棋局下
- **围棋 19 路**：中国规则——提子（无气整组拿掉）、禁自杀、打劫、双 pass
  数子终局（活子 + 围空，白贴目 7.5）；三档 AI（贪心提子 / 救打吃 /
  蒙特卡洛演播），高级档带区域偏好 + 进化档案
- **中国象棋**：9 路 10 行全规则——马腿、象眼不过河、士帅九宫、炮隔子吃、
  兵过河横走、将帅照面，将死或困毙判负；两段式走子（点自己的子选中，
  绿点标落点、红圈标可吃）；三档 AI（贪吃手气 / 救根 / 3 层 α-β 搜索 + 开局库），
  高级档同样吃进化档案；楚河汉界、九宫斜线、中文数字坐标全套手绘
- **「游戏」菜单栏**：悔棋 / 新开局·换难度 / 回大厅 / 难度单选（选了立即重开），
  与 `F1`/`F2`/`F3` 快捷键同效
- **窗口可缩放**：窗口任意拉大缩小，棋盘与大厅等比缩放居中铺满
  （`BoardFit` 设计坐标 ↔ 组件坐标适配，画法与命中判断零改动）

### Fixed
- **吃子留影子**（象棋引擎）：`move()` 吃掉子后死子留在原格，继续在原位将军，
  把合法吃子全过滤成"违规"——现在死子只活在着法记录里，悔棋照常还原
- **Dock 图标**：`nohup` 直拉 bundle 二进制时 LaunchServices 把 Dock 条目
  归给启动器（黑窗口 exec 图标）；`open` 启动归位，另把 512px PNG 打进 jar
  并 `setIconImage`，`java -cp` 开发模式也不再挂 java 杯子

### Changed
- 项目结构重组：`model/` + `core/` SPI + `gomoku/` / `go/` / `xiangqi/` 棋种包 +
  `ui/` 面板层；`BoardPanel` 泛化出 `cellSize()` / `bottomMargin()` 钩子，
  加新棋 = 一个 `Game` + 一个面板子类 + `App` 挂一行
- 测试 30 → **121**：棋规引擎、AI 行为、UI 端到端全覆盖
  （含无头渲染回归、2×/3× 窗口点击命中、菜单动作全流程）

## [1.0.3] - 2026-12-12

### Added
- **终局覆盖层**：对局结束弹出居中卡片（黑棋胜 / 白棋胜 / 平局 + 手数），
  点 **再来一局**（同难度重开）或 **换难度**；`R` / `Enter` 同快捷键重开，
  连线红圈在纱幕下仍隐约可见
- 测试密闭化：`GamePanel` 增加包级构造器注入 `Profile`，`GamePanelTest` /
  `AiPlayerTest` 改用 `@TempDir` 临时档案

### Fixed
- **Windows CJK 应用名（终修）**：v1.0.2 的 Args 探针实锤 `??` 碎在 JLI 启动
  stub 层——Windows 的 stub 按系统 ANSI 代码页（cp1252）转宽字符命令行，
  `java.exe` 自己收到的就是 `??`，`chcp` / `JAVA_TOOL_OPTIONS` 都够不着。
  现在 Windows 给 jpackage ASCII 名 `shoutan`，打包后安装包文件名改回
  `手谈-<版本>.exe`；mac 的 stub 走 UTF-8，不受影响继续叫 `手谈`
- 测试不再双向污染用户真档案 `~/.gomoku`：UI 测试的开局记录与 AiPlayerTest
  的开局库读取此前共用一份，残留的高计数开局条目会顶掉测试刚记的应招
- **Windows jpackage 绝对路径**：Git Bash 的 `$PWD` 是 MSYS 形态 `/d/a/...`，
  脚本的 `MSYS2_ARG_CONV_EXCL='*'` 关了自动转换后原样进 jpackage，原生 exe
  不认（首跑被名字错盖住——validate 先抛 name，名字过了才轮到查 runtime 目录）。
  现在 Windows 用 `cygpath -m` 转成 `D:/...` 再传

## [1.0.2] - 2026-12-12

### Added
- **应用图标**：Java2D 矢量生成（`tools/IconGen.java`）——木纹棋盘圆角方底 +
  黑白双子对角咬合 + 朱印「手」；macOS `.icns`（10 尺寸）/ Windows `.ico`（7 尺寸）
  全套产出（`tools/make-ico.py`），jpackage `--icon` 双平台生效，
  Dock / Finder 不再是 JDK 默认图标

### Fixed
- **Windows 上的 CJK 应用名**（`Invalid Application name: ??`）：v1.0.1 的
  `JPACKAGE_DEBUG` 抓到解析前 argv，`--name 手谈` 被 jpackage 启动 stub 按系统
  ANSI 代码页（cp1252）转成了 `??`。现在打包脚本 `chcp 65001` 切控制台 UTF-8 +
  `JAVA_TOOL_OPTIONS` 再声明一层 UTF-8，并内置 Args 探针——万一再挂，
  日志直接显示名字碎在哪一层
- `.gitignore` 的 `*.png` 规则误伤 `docs/screenshot.png`（README 配图 404）

## [1.0.1] - 2026-12-12

### Changed
- **品牌更名**：应用从「五子棋」更名为「**手谈**」，为将来收录更多棋类留出空间
  - artifactId `gomoku` → `shoutan`，安装包/窗口标题同步更名
- **依赖与插件升级到最新稳定版**：
  - JUnit Jupiter 5.10.2 → 6.1.3
  - maven-compiler-plugin 3.13.0 → 3.16.0
  - maven-surefire-plugin 3.2.5 → 3.6.1
  - exec-maven-plugin 3.2.0 → 3.8.0
  - maven-jar-plugin 3.4.1 → 3.5.1

### Fixed
- **Windows jpackage 失败**（`Error: Invalid Option`）：打包脚本禁用 Git Bash 的
  MSYS2 参数路径转换（`MSYS2_ARG_CONV_EXCL`）、路径改传绝对路径，并开启
  `JPACKAGE_DEBUG` 让失败时日志直接打印解析前的完整参数列表

### Added
- 根目录 [CHANGELOG.md](CHANGELOG.md)：每次发版记录版本、日期与变更内容
- Release 说明正文自动取自 CHANGELOG 对应版本段落
- LICENSE（MIT）
- README 全面改版

## [1.0.0] - 2026-12-12

首个正式版本。

### Changed
- 项目从 vdesktop 历史仓库改造为五子棋专项：删除无关代码，仅保留棋类内核，
  JDK 要求提升到 **21**

### Added
- **五子棋人机对战**：19×19 棋盘，Swing 手绘渲染，鼠标落子、F1 重开、F2 悔棋
- **三档 AI 难度**：初级（浅层搜索）/ 中级（威胁评估）/ 高级（深度搜索 + 启发式），
  每局开始前选择
- **高级 AI 自动进化**：持久化学习人类的落子习惯（`~/.gomoku/ai-profile.properties`），
  越下越懂你
- **30 个单元/集成测试**：棋型算法、AI 行为、UI 交互（headless 渲染回归）
- **免安装原生打包**：jlink 精简运行时 + jpackage（.app / .dmg / .exe），
  用户双击即玩，无需 JDK
- **GitHub Actions 发版流水线**：推送 `v*` tag 自动打包 macOS / Windows 双平台
  并发布到 GitHub Releases
