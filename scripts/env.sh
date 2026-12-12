#!/usr/bin/env bash
# 用法：在产品目录执行   source scripts/env.sh
# 作用：挂上构建所需的工具链（JDK / Android SDK / Gradle 用户目录）。
#
# 工具链不属于产品，放在 inner ai/AI tools/android/。
# 查找顺序：
#   1. 环境变量 AIR_TOOLS_ANDROID（想指到别处时自己设）
#   2. 本机默认位置 ../../../AI tools/android（相对产品目录）
#   3. 都没有就沿用当前环境里已有的 JAVA_HOME / ANDROID_HOME / GRADLE_USER_HOME
# 兼容 bash 与 zsh。

_env_src="${BASH_SOURCE:-$0}"
AIRBRIDGE_ROOT="$(cd "$(dirname "$_env_src")/.." && pwd)"

_default_android_tools="$(cd "$AIRBRIDGE_ROOT/../../.." 2>/dev/null && pwd)/AI tools/android"
ANDROID_TOOLS="${AIR_TOOLS_ANDROID:-$_default_android_tools}"

if [ -d "$ANDROID_TOOLS/jdk-17" ]; then
  export JAVA_HOME="$ANDROID_TOOLS/jdk-17/Contents/Home"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

if [ -d "$ANDROID_TOOLS/android-sdk" ]; then
  export ANDROID_HOME="$ANDROID_TOOLS/android-sdk"
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
  export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
fi

if [ -d "$ANDROID_TOOLS/gradle-home" ]; then
  export GRADLE_USER_HOME="$ANDROID_TOOLS/gradle-home"
fi

export AIRBRIDGE_ROOT ANDROID_TOOLS
unset _env_src _default_android_tools
