#!/usr/bin/env bash
# 一键构建 debug APK，产物复制到 dist/AirBridge-debug.apk。
# 额外参数原样传给 Gradle，例如：scripts/build.sh --info
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=scripts/env.sh
source "$ROOT/scripts/env.sh"

cd "$ROOT"
./gradlew assembleDebug "$@"

mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/AirBridge-debug.apk
echo "已生成：$ROOT/dist/AirBridge-debug.apk"
