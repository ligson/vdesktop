# Changelog

手谈（ShouTan）的所有 notable 变更都记录在这里。

格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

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