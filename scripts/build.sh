#!/usr/bin/env bash
# 一键构建 APK，产物复制到 dist/AirBridge-v<version>.apk。
# 额外参数原样传给 Gradle，例如：scripts/build.sh --info
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=scripts/env.sh
source "$ROOT/scripts/env.sh"

cd "$ROOT"
# Kotlin 会把 BuildConfig.VERSION_NAME / VERSION_CODE 常量内联进调用方字节码；
# 只改版本号时增量编译和 Gradle 构建缓存可能复用旧字面量，导致界面/更新检查显示旧版本。
# 因此这里清理构建产物并跳过构建缓存，确保版本号重新内联。
./gradlew clean assembleDebug --no-build-cache "$@"

VERSION="$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
OUT="dist/AirBridge-v${VERSION}.apk"
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk "$OUT"
echo "已生成：$ROOT/$OUT"
