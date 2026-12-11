# 发版流程

## 规则

用户说"**发版**"时，执行：

1. **版本号加一**：`pom.xml` 里项目版本的**最后一段 +1**
   （`1.0.0` → `1.0.1` → `1.0.2` …；大改造才动中间段）；
2. **提交**：把改动（含版本号）commit 到 `master`；
3. **打 tag**：`git tag v<版本>`（如 `v1.0.1`）；
4. **推送**：`git push origin master && git push origin v<版本>`。

推 tag 即触发 `.github/workflows/release.yml`，两个平台并行打包，
产物上传到以该 tag 命名的 GitHub Release，用户直接下载安装。

```bash
# 一条龙（假设 1.0.0 -> 1.0.1）
sed -i '' 's|<version>1.0.0</version>|<version>1.0.1</version>|' pom.xml   # macOS sed
git commit -am "release v1.0.1"
git tag v1.0.1
git push origin master && git push origin v1.0.1
```

预发布：tag 里带 `-`（如 `v1.0.1-rc1`）时 Release 自动标记为 pre-release。

## Action 做了什么

`release.yml`，触发条件 `push: tags: v*`，矩阵两个 job：

| 平台 | runner | jpackage 类型 | 产物 |
|------|--------|--------------|------|
| macOS (arm64) | macos-latest | `dmg` | `五子棋-<版本>.dmg` |
| Windows (x64) | windows-latest | `exe` | `五子棋-<版本>.exe`（Inno Setup，choco 现装） |

每个 job：checkout → Temurin JDK 21 → `scripts/package-app.sh <类型>`
（jlink 裁运行时 + jpackage 打包）→ `softprops/action-gh-release@v2`
上传 `target/dist/*` 到 Release 并自动生成 release notes。

## 本地手动打包

```bash
./scripts/package-app.sh          # target/dist/五子棋.app（本机双击即玩）
./scripts/package-app.sh dmg      # .dmg
./scripts/package-app.sh exe      # .exe（需在 Windows 上）
MVN_SETTINGS=/path/settings.xml ./scripts/package-app.sh   # 公司 maven 镜像慢时
```

版本号：脚本优先读环境变量 `APP_VERSION`（workflow 传 tag），否则读 pom。

## 给用户的话（Release 说明里可提）

- **macOS**：包未签名/未公证，下载后首次打开若被 Gatekeeper 拦，
  **右键 → 打开**（或 系统设置 → 隐私与安全性 → 仍要打开）。
- **Windows**：未签名，SmartScreen 提示时点 **仍要运行**。
- 两者都内嵌精简 JRE（jlink，约 48M），**用户无需安装任何 JDK**。
- jpackage 不交叉编译：mac 包在 mac 上打，Windows 包在 Windows runner 上打。
- Intel Mac 需要 x64 包的话：矩阵加一个 `macos-13`（Intel）job 即可。