const path = require('path');
const fs = require('fs');
const { execFileSync } = require('child_process');

/**
 * macOS 打包后对整个 .app 做 ad-hoc 签名。
 * 不签名时 Electron 二进制自带的是 linker-signed 签名，写入 Info.plist / 资源后会被破坏，
 * 浏览器下载后 Gatekeeper 会直接提示“已损坏，无法打开”；重新 ad-hoc 签名后
 * 会变成正常的未验证开发者提示，用户可以在系统设置 → 隐私与安全性里允许打开。
 */
module.exports = async function afterPack(context) {
  if (context.electronPlatformName !== 'darwin') return;
  const appName = `${context.packager.appInfo.productFilename}.app`;
  const appPath = path.join(context.appOutDir, appName);
  if (!fs.existsSync(appPath)) throw new Error(`app bundle not found: ${appPath}`);
  execFileSync('/usr/bin/codesign', ['--force', '--deep', '--sign', '-', appPath], { stdio: 'inherit' });
  execFileSync('/usr/bin/codesign', ['--verify', '--deep', '--strict', '--verbose=2', appPath], { stdio: 'inherit' });
};
