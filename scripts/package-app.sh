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

APP_NAME="手谈"
TYPE="${1:-app-image}"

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

JAR=$(ls target/shoutan-*.jar 2>/dev/null | head -1)
[ -n "$JAR" ] || { echo "!! target/ 下没有 shoutan-*.jar"; exit 1; }

# 2. jlink 精简运行时（Swing 只需要 java.desktop，依赖会自动带上）
echo "==> jlink"
rm -rf target/runtime target/dist target/jar
jlink --add-modules java.base,java.desktop --output target/runtime \
      --strip-debug --no-header-files --no-man-pages --compress=zip-9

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
#   MSYS2_ARG_CONV_EXCL  关掉 Git Bash 的 POSIX->Windows 路径参数转换，
#                        避免 jpackage 收到的参数被 msys2 改写
#   JPACKAGE_DEBUG       jpackage 解析参数前把完整 argv 打进日志，
#                        万一再报 Invalid Option 可直接看到是哪个 token 惹的祸
export MSYS2_ARG_CONV_EXCL='*'
export JPACKAGE_DEBUG=true
jpackage \
  --type "$TYPE" \
  --input "$PWD/target/jar" \
  --main-jar "$(basename "$JAR")" \
  --main-class org.ligson.chess.Main \
  --name "$APP_NAME" \
  --app-version "$APP_VERSION" \
  --icon "$ICON" \
  --runtime-image "$PWD/target/runtime" \
  --dest "$PWD/target/dist"

echo
echo "打包完成："
ls -lh target/dist/ | awk 'NR>1 {print "  " $NF "  (" $5 ")"}'