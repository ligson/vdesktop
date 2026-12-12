# 发版流程

## 规则

用户说"**发版**"时，执行：

1. **版本号加一**：`pom.xml` 里项目版本的**最后一段 +1**
   （`1.0.0` → `1.0.1` → `1.0.2` …；大改造才动中间段）；
2. **写 Changelog**：在根目录 `CHANGELOG.md` 顶部（格式说明之后）新增一段
   `## [x.y.z] - YYYY-MM-DD`，写下本次的变更内容（Changed / Added / Fixed）——
   这段会原样成为 GitHub Release 的说明正文；
3. **提交**：把改动（含版本号 + CHANGELOG）commit 到 `master`；
4. **打 tag**：`git tag v<版本>`（如 `v1.0.1`）；
5. **推送**：`git push origin master && git push origin v<版本>`。

推 tag 即触发 `.github/workflows/release.yml`，两个平台并行打包，
产物上传到以该 tag 命名的 GitHub Release，用户直接下载安装。

```bash
# 一条龙（假设 1.0.0 -> 1.0.1），CHANGELOG.md 手工/由 Claude 写好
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
| macOS (arm64) | macos-latest | `dmg` | `手谈-<版本>.dmg` |
| Windows (x64) | windows-latest | `exe` | `手谈-<版本>.exe`（WiX MSI 的 exe 包装） |

Windows 的 `--name` 只能给 ASCII `shoutan`（JLI stub 按 cp1252 解命令行，
中文变 `??`），脚本打完包把安装包文件名改回 `手谈-` 前缀；
安装后的开始菜单/目录名仍是 `shoutan`。

每个 job：checkout → Temurin JDK 21 → `scripts/package-app.sh <类型>`
（jlink 裁运行时 + jpackage 打包）→ 从 `CHANGELOG.md` 截取本版本段落作正文 →
`softprops/action-gh-release@v2` 上传 `target/dist/*` 到 Release。

### Windows 安装器：装哪了、怎么找（v1.1.0 实锤 + 修复）

jpackage 的 `--type exe` 不是独立安装器，是 **msiwrapper.exe 包一个 WiX MSI**
（`WinExeBundler` 源码：先出 msi 再嵌壳），构建只用 WiX 的 candle/light，
windows runner 镜像自带，**不需要 Inno Setup**（workflow 里那步 choco
innosetup 是陪跑，已删）。

v1.1.0 及之前的包没传任何 `--win-*` 选项，而 jpackage 的默认值（均出自
jdk-21 jdk.jpackage 源码）是：

| 选项 | 默认 | 后果 |
|------|------|------|
| `--win-dir-chooser` | 无此页 | 安装器不问位置，一键闷头装 |
| （安装目录） | system-wide → `C:\Program Files\shoutan` | 普通用户找不到 |
| `--win-menu` | **false** | 开始菜单没入口 |
| `--win-shortcut` | **false** | 桌面没图标 |

三缺二 = 装进 Program Files 且无任何快捷方式，人间蒸发。修复：脚本对
exe/msi 类型固定传 `--win-dir-chooser --win-menu --win-shortcut`，
另加固定 `--win-upgrade-uuid 1369e276-…`（不传则每次构建随机升级码，
升级时旧版本不被卸载、越积越多）。修复留在 master，**随下一个版本
的包生效**（v1.1.0 资产不重打，已决定不原地重推 tag）。

**已经装了 v1.1.0 的用户**：程序在 `C:\Program Files\shoutan\shoutan.exe`；
重装新包前先在"设置 → 应用"里卸掉旧的（旧包升级码是随机的，新包装上
不会自动替换它，得手动卸或删目录）。

### 资产命名的边角（v1.1.0 实锤，自 v1.0.0 如此，不是回归）

GitHub release 资产的 **`name` 字段只认 ASCII**：空格变点、中文直接剔掉，
所以上传的 `手谈-1.1.0.dmg` 落库成 `-1.1.0.dmg`（原始下载 URL 的 slug 也就长这样）。
`softprops/action-gh-release@v2` 发现落库名 ≠ 文件名后会把原名写回 **`label`** 字段——
Release 页面和下载按钮显示的都是 label（`手谈-1.1.0.dmg`），功能与观感都没损失，
纯粹是 URL 丑一点。服务端规则，客户端改不动；本地打包名一直是对的
（jpackage 直接吐 `手谈-<版本>.dmg`，Zulu/Temurin、有无 LANG 都验过）。

## 本地手动打包

```bash
./scripts/package-app.sh          # target/dist/手谈.app（本机双击即玩）
./scripts/package-app.sh dmg      # .dmg
./scripts/package-app.sh exe      # .exe（需在 Windows 上）
MVN_SETTINGS=/path/settings.xml ./scripts/package-app.sh   # 公司 maven 镜像慢时
```

版本号：脚本优先读环境变量 `APP_VERSION`（workflow 传 tag），否则读 pom。
排障：脚本已 `export JPACKAGE_DEBUG=true`，jpackage 报 `Invalid Option` 之类
的错时，日志开头会打印解析前的完整参数列表，对着找惹祸的 token 即可。
Windows 上踩过的两层坑都在脚本里修掉了，记在此处备查：

- `--name` 过 JLI 启动 stub 时被 cp1252 吃成 `??`（见 CHANGELOG 1.0.3）；
- MSYS 绝对路径 `/d/a/...` 原样进原生 jpackage →
  `Specified runtime image directory ... does not exist`，
  需 `cygpath -m` 转 `D:/...`。validate 按 name → runtime 目录的顺序抛错，
  前一个修好之前后一个会一直被盖住。

## 发版失败：修脚本，不升版本

打包挂掉通常是 `scripts/package-app.sh` / `release.yml` 的问题，与应用本身无关，
**不该烧一个新版本号**。流程：修好 commit 到 master → 把 tag 原地挪过去重推，
版本号不变：

```bash
git push origin master
git tag -d v1.0.3 && git push origin :refs/tags/v1.0.3   # 删旧 tag
git tag v1.0.3 && git push origin v1.0.3                  # 新 commit 重打
```

推 tag 即重跑两个 job。两个实测到的边角情况：

- **删 tag 会连旧 Release 带资产一起删掉**，重推后由新 run 的 publish 步重建
  （正文、资产都会回来）；重打期间旧 run 若已发布过，以新 run 的产物为准；
- macos runner 偶尔排队几分钟，windows 先出包、先重建 Release 都正常。

收尾到 Release 页核一遍资产列表（应恰为 `手谈-<版本>.dmg` + `手谈-<版本>.exe`
两件）即可。

## 给用户的话（Release 说明里可提）

- **macOS**：包未签名/未公证，下载后首次打开若被 Gatekeeper 拦，
  **右键 → 打开**（或 系统设置 → 隐私与安全性 → 仍要打开）。
- **Windows**：未签名，SmartScreen 提示时点 **仍要运行**。
  安装器可选安装位置，装完开始菜单和桌面都有 `shoutan` 入口。
- 两者都内嵌精简 JRE（jlink，约 48M），**用户无需安装任何 JDK**。
- jpackage 不交叉编译：mac 包在 mac 上打，Windows 包在 Windows runner 上打。
- Intel Mac 需要 x64 包的话：矩阵加一个 `macos-13`（Intel）job 即可。