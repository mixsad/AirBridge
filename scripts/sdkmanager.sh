#!/usr/bin/env bash
# 包装 sdkmanager。
#
# 工具链路径里如果有空格（比如 "inner ai"），sdkmanager 自带的启动脚本会把
# classpath 拆断，报"找不到或无法加载主类"。这里把 cmdline-tools 复制到
# 无空格的临时目录再执行，SDK 组件仍然装进 ANDROID_HOME 指向的真实 SDK
# （默认是 inner ai/AI tools/android/android-sdk）。
#
# 用法：
#   scripts/sdkmanager.sh --list
#   scripts/sdkmanager.sh "platform-tools" "platforms;android-36"
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=scripts/env.sh
source "$ROOT/scripts/env.sh"

if [ $# -eq 0 ]; then
  echo "用法：scripts/sdkmanager.sh <参数...>" >&2
  echo "例如：scripts/sdkmanager.sh --list" >&2
  echo "      scripts/sdkmanager.sh \"platforms;android-36\"" >&2
  exit 1
fi

TMP_SDK="$(mktemp -d /tmp/airbridge-sdk.XXXXXX)"
cleanup() { rm -rf "$TMP_SDK"; }
trap cleanup EXIT

mkdir -p "$TMP_SDK/cmdline-tools"
cp -R "$ANDROID_HOME/cmdline-tools/latest" "$TMP_SDK/cmdline-tools/latest"
"$TMP_SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" "$@"
