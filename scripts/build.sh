#!/usr/bin/env bash
# 一键构建 APK，产物复制到 dist/AirBridge-v<version>.apk。
# 额外参数原样传给 Gradle，例如：scripts/build.sh --info
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=scripts/env.sh
source "$ROOT/scripts/env.sh"

cd "$ROOT"
./gradlew assembleDebug "$@"

VERSION="$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
OUT="dist/AirBridge-v${VERSION}.apk"
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk "$OUT"
echo "已生成：$ROOT/$OUT"
