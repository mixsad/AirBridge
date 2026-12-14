#!/bin/sh
set -eu

mkdir -p dist
cp server.js run.sh dist/
if [ -f bark.key ]; then
  cp bark.key dist/
fi
chmod 755 dist/run.sh
