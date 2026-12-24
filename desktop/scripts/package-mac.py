#!/usr/bin/env python3
"""把签名后的 AirBridge.app 和图文安装教程一起打成 macOS 分发包。

zip 由 Python 标准库写出：中文文件名带 UTF-8 标记（任何解压工具都不会乱码），
保留 Electron Framework 内的符号链接，不携带 ._ AppleDouble 扩展属性文件。
"""
import json
import os
import stat
import sys
import zipfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..'))
RELEASE = os.path.join(ROOT, 'release')
INSTALLER = os.path.join(ROOT, 'installer')
VERSION = json.load(open(os.path.join(ROOT, 'package.json'), encoding='utf-8'))['version']


def add_tutorial(zf, source_name, arcname):
    raw = open(os.path.join(INSTALLER, source_name), encoding='utf-8').read()
    data = raw.replace('{{VERSION}}', VERSION).encode('utf-8')
    info = zipfile.ZipInfo(arcname)
    info.compress_type = zipfile.ZIP_DEFLATED
    info.external_attr = (stat.S_IFREG | 0o644) << 16
    zf.writestr(info, data)


def add_app(zf, app_dir, arc_root='AirBridge.app'):
    for dirpath, dirnames, filenames in os.walk(app_dir):
        dirnames.sort()
        filenames.sort()
        link_dirs = sorted(d for d in dirnames if os.path.islink(os.path.join(dirpath, d)))
        for name in filenames + link_dirs:
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, app_dir).replace(os.sep, '/')
            arc = f'{arc_root}/{rel}'
            if os.path.islink(full):
                info = zipfile.ZipInfo(arc)
                info.compress_type = zipfile.ZIP_STORED
                info.external_attr = (stat.S_IFLNK | 0o777) << 16
                zf.writestr(info, os.readlink(full))
            else:
                zf.write(full, arc)


def package_arch(app_dir_name, arch):
    app_dir = os.path.join(RELEASE, app_dir_name, 'AirBridge.app')
    if not os.path.isdir(app_dir):
        return
    zip_path = os.path.join(RELEASE, f'AirBridge-Desktop-{VERSION}-mac-{arch}.zip')
    if os.path.exists(zip_path):
        os.remove(zip_path)
    with zipfile.ZipFile(zip_path, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        add_app(zf, app_dir)
        add_tutorial(zf, '安装教程.html', '安装教程.html')
        add_tutorial(zf, '安装教程.txt', '安装教程.txt')
    with zipfile.ZipFile(zip_path) as zf:
        names = zf.namelist()
        top = [n for n in names if '/' not in n]
        if '安装教程.html' not in top or '安装教程.txt' not in top:
            raise SystemExit(f'unexpected zip contents for {arch}: {top}')
        if not any(n == 'AirBridge.app/Contents/MacOS/AirBridge' for n in names):
            raise SystemExit(f'AirBridge executable missing in {arch} zip')
        links = [i for i in zf.infolist() if stat.S_ISLNK(i.external_attr >> 16)]
        print(f'[package-mac] {os.path.basename(zip_path)} {os.path.getsize(zip_path) / 1048576:.1f} MB, '
              f'entries={len(names)}, symlinks={len(links)}, tutorial_utf8={zf.getinfo("安装教程.html").flag_bits & 0x800 != 0}')


def main():
    package_arch('mac-arm64', 'arm64')
    package_arch('mac', 'x64')


if __name__ == '__main__':
    main()
