#!/usr/bin/env bash
#
# 把手谈打包成"用户双击即玩、无需装 JDK"的原生应用。
#
# 原理：jlink 从 JDK 裁出只含 java.base + java.desktop 的精简运行时，
#       jpackage 把它和 jar 一起塞进一个原生 .app / .dmg（Windows 上同样
#       的命令出 .exe / .msi）。用户机器上不需要任何 JDK。
#
# 用法：
#   ./scripts/package-app.sh            # -> target/dist/手谈.app（本机双击即可）
#   ./scripts/package-app.sh dmg        # -> target/dist/手谈.dmg（分发安装包）
#
# 环境变量：
#   MVN_SETTINGS  传给 mvn -s 的 settings.xml（公司镜像慢时用，如 aliyun 镜像）
#   APP_VERSION   包版本号（发版 workflow 传 tag；缺省读 pom）
set -euo pipefail
cd "$(dirname "$0")/.."

TYPE="${1:-app-image}"

# 应用名：mac 的 JLI stub 按 UTF-8 解命令行，中文名直接过；
# Windows 的 stub 按系统 ANSI 代码页（cp1252）转宽字符命令行，手谈 会变 ??
# （v1.0.2 的 Args 探针实锤：java.exe 自己收到的就是 ??，chcp/JTO 都救不了）。
# 所以 Windows 只给 jpackage ASCII 名，打完包再把安装包文件名改回中文。
if [ "$(uname -s)" = "Darwin" ]; then
  APP_NAME="手谈"
else
  APP_NAME="shoutan"
fi

# 版本号：环境变量优先（发版 workflow 传 tag），否则读 pom 里的项目版本
APP_VERSION="${APP_VERSION:-$(sed -n 's/.*<version>\(.*\)<\/version>.*/\1/p' pom.xml | head -1)}"
APP_VERSION="${APP_VERSION#v}"
[ -n "$APP_VERSION" ] || APP_VERSION="1.0"

# 1. 打 jar
echo "==> mvn package (version $APP_VERSION, type $TYPE)"
MVN_ARGS=(package -DskipTests)
if [ -n "${MVN_SETTINGS:-}" ]; then
  MVN_ARGS=(-s "$MVN_SETTINGS" "${MVN_ARGS[@]}")
fi
mvn -q "${MVN_ARGS[@]}"

# 取本次构建的 jar：按版本号精确匹配（本地 target/ 会攒旧 jar，
# ls | head -1 按字母序会抓错，比如 1.0.1 排在 1.0.3 前面）；
# 匹配不上再退回最新的 shoutan-*.jar
JAR="target/shoutan-${APP_VERSION}.jar"
[ -f "$JAR" ] || JAR=$(ls -t target/shoutan-*.jar 2>/dev/null | head -1)
[ -n "$JAR" ] || { echo "!! target/ 下没有 shoutan-*.jar"; exit 1; }
echo "==> 打进包里的 jar: $JAR"

# 2. jlink 精简运行时（Swing 只需要 java.desktop，依赖会自动带上）
echo "==> jlink"
rm -rf target/runtime target/dist target/jar
jlink --add-modules java.base,java.desktop --output target/runtime \
      --strip-debug --no-header-files --no-man-pages --compress=zip-9

# 2.5 Windows 专用：CJK 应用名保护 + 探针
#     根因（JPACKAGE_DEBUG 抓到的解析前 argv）：jpackage.exe 启动 stub 用系统
#     ANSI 代码页（en-US runner 上是 cp1252）转换宽字符命令行，--name 手谈
#     变成 ?? -> Invalid Application name: ??（mac 的 stub 走 UTF-8 所以没事）
#       chcp 65001        控制台代码页切 UTF-8
#       JAVA_TOOL_OPTIONS JVM 侧再声明一层 UTF-8
#       ArgsProbe         万一再挂，日志直接看到名字在哪一层碎的
if [ "$(uname -s)" != "Darwin" ]; then
  chcp.com 65001 >/dev/null 2>&1 || true
  export JAVA_TOOL_OPTIONS="-Dsun.jnu.encoding=UTF-8 -Dfile.encoding=UTF-8"
  cat > target/ArgsProbe.java <<'EOF'
public class ArgsProbe {
    public static void main(String[] args) {
        System.out.println("probe jnu=" + System.getProperty("sun.jnu.encoding"));
        for (String a : args) System.out.println("probe ARG[" + a + "]");
    }
}
EOF
  javac -d target target/ArgsProbe.java
  java -cp target ArgsProbe "$APP_NAME" || true
fi

# 3. 图标：mac 吃 .icns，Windows 吃 .ico（源在 tools/IconGen.java + tools/make-ico.py）
if [ "$(uname -s)" = "Darwin" ]; then
  ICON="resources/shoutan.icns"
else
  ICON="resources/shoutan.ico"
fi
[ -f "$ICON" ] || { echo "!! 缺 $ICON（重新生成见 tools/IconGen.java）"; exit 1; }

# 4. jpackage 打原生包
#    注意 input 必须是只含 jar 的目录：直接 --input target 会把输出目录
#    target/dist 也当输入，套娃递归直到路径超长
mkdir -p target/jar
cp "$JAR" target/jar/
echo "==> jpackage"
# Windows 专用保险：
#   MSYS2_ARG_CONV_EXCL  关掉 Git Bash 的 POSIX->Windows 路径参数自动转换，
#                        避免 jpackage 收到的参数被 msys2 改写
#   JPACKAGE_DEBUG       jpackage 解析参数前把完整 argv 打进日志，
#                        万一再报 Invalid Option 可直接看到是哪个 token 惹的祸
#
# 路径坑（v1.0.3 首跑暴露的第二层）：关掉自动转换之后，$PWD 的 MSYS 形态
# /d/a/... 就原样进 jpackage，而它是原生 exe 不认这种路径——
# "Specified runtime image directory ... does not exist"。
# 之前没暴露是因为 DeployParams.validate 先抛名字错，把路径错盖住了。
# 所以 Windows 上用 cygpath -m 手动转成 D:/... 再传（mac 原样）。
export MSYS2_ARG_CONV_EXCL='*'
export JPACKAGE_DEBUG=true
if [ "$(uname -s)" = "Darwin" ]; then
  ROOT="$PWD"
else
  ROOT="$(cygpath -m "$PWD")"
fi

# 4.5 Windows 安装器体验（v1.1.0 用户实锤：装完没位置可选、找不到装哪了）。
#     jpackage 的 exe = msiwrapper.exe 包一个 WiX MSI，以下默认值全来自
#     jdk-21 jdk.jpackage 源码（WixAppImageFragmentBuilder / WixUiFragmentBuilder）：
#       --win-dir-chooser  不传就没有"选择安装位置"页，一键闷头装
#       默认安装目录        system-wide -> C:\Program Files\shoutan
#       --win-menu         不传（默认 false）→ 开始菜单没入口
#       --win-shortcut     不传（默认 false）→ 桌面没图标
#     三个都不传 = 装进 Program Files 且无任何快捷方式，人间蒸发。
#     --win-upgrade-uuid   不传则每次构建随机生成升级码，升级时旧版本
#                          不被卸载、越积越多；固定一个 UUID 让升级真正替换。
WIN_INSTALLER_OPTS=()
if [ "$(uname -s)" != "Darwin" ] && [ "$TYPE" != "app-image" ]; then
  WIN_INSTALLER_OPTS=(
    --win-dir-chooser
    --win-menu
    --win-shortcut
    --win-upgrade-uuid 1369e276-e275-4ac7-8e3f-5d2734475157
  )
fi

jpackage \
  --type "$TYPE" \
  --input "$ROOT/target/jar" \
  --main-jar "$(basename "$JAR")" \
  --main-class org.ligson.chess.Main \
  --name "$APP_NAME" \
  --app-version "$APP_VERSION" \
  --icon "$ICON" \
  --runtime-image "$ROOT/target/runtime" \
  --dest "$ROOT/target/dist" \
  ${WIN_INSTALLER_OPTS[@]+"${WIN_INSTALLER_OPTS[@]}"}

# 5. Windows：安装包文件名改回品牌名（安装后的开始菜单/目录仍是 shoutan，
#    中文名只活在 release 资产名上——stub 只认 ASCII 是它的上限）
if [ "$(uname -s)" != "Darwin" ]; then
  for f in target/dist/shoutan-*.exe target/dist/shoutan-*.msi; do
    [ -e "$f" ] || continue
    mv "$f" "target/dist/手谈-${f#target/dist/shoutan-}"
  done
fi

echo
echo "打包完成："
ls -lh target/dist/ | awk 'NR>1 {print "  " $NF "  (" $5 ")"}'