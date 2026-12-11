#!/usr/bin/env bash
#
# 把五子棋打包成"用户双击即玩、无需装 JDK"的原生应用。
#
# 原理：jlink 从 JDK 裁出只含 java.base + java.desktop 的精简运行时，
#       jpackage 把它和 jar 一起塞进一个原生 .app / .dmg（Windows 上同样
#       的命令出 .exe / .msi）。用户机器上不需要任何 JDK。
#
# 用法：
#   ./scripts/package-app.sh            # -> target/dist/五子棋.app（本机双击即可）
#   ./scripts/package-app.sh dmg        # -> target/dist/五子棋.dmg（分发安装包）
#
# 环境变量：
#   MVN_SETTINGS  传给 mvn -s 的 settings.xml（公司镜像慢时用，如 aliyun 镜像）
#   APP_VERSION   包版本号（发版 workflow 传 tag；缺省读 pom）
set -euo pipefail
cd "$(dirname "$0")/.."

APP_NAME="五子棋"
TYPE="${1:-app-image}"

# 版本号：环境变量优先（发版 workflow 传 tag），否则读 pom 里的项目版本
APP_VERSION="${APP_VERSION:-$(sed -n 's/.*<version>\(.*\)<\/version>.*/\1/p' pom.xml | head -1)}"
APP_VERSION="${APP_VERSION#v}"
[ -n "$APP_VERSION" ] || APP_VERSION="1.0"

# 1. 打 jar
MVN_ARGS=(package -DskipTests)
if [ -n "${MVN_SETTINGS:-}" ]; then
  MVN_ARGS=(-s "$MVN_SETTINGS" "${MVN_ARGS[@]}")
fi
mvn -q "${MVN_ARGS[@]}"

JAR=$(ls target/gomoku-*.jar 2>/dev/null | head -1)
[ -n "$JAR" ] || { echo "!! target/ 下没有 gomoku-*.jar"; exit 1; }

# 2. jlink 精简运行时（Swing 只需要 java.desktop，依赖会自动带上）
rm -rf target/runtime target/dist target/jar
jlink --add-modules java.base,java.desktop --output target/runtime \
      --strip-debug --no-header-files --no-man-pages --compress=zip-9

# 3. jpackage 打原生包
#    注意 input 必须是只含 jar 的目录：直接 --input target 会把输出目录
#    target/dist 也当输入，套娃递归直到路径超长
mkdir -p target/jar
cp "$JAR" target/jar/
jpackage \
  --type "$TYPE" \
  --input target/jar \
  --main-jar "$(basename "$JAR")" \
  --main-class org.ligson.chess.Main \
  --name "$APP_NAME" \
  --app-version "$APP_VERSION" \
  --runtime-image target/runtime \
  --dest target/dist

echo
echo "打包完成："
ls -lh target/dist/ | awk 'NR>1 {print "  " $NF "  (" $5 ")"}'