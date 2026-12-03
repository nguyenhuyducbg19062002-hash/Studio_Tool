#!/bin/bash
# Bam dup chuot vao file nay tren may Mac de tao file cai dat Vidora Studio (.dmg).
# Can cai Node.js 20 (nodejs.org) truoc.
cd "$(dirname "$0")" || exit 1
if ! command -v npm >/dev/null 2>&1; then
  export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
fi
if ! command -v npm >/dev/null 2>&1; then
  echo "Chua co Node.js. Tai ban LTS tai https://nodejs.org roi chay lai file nay."
  read -r -p "Bam Enter de dong..." _; exit 1
fi
# node_modules copy tu Windows sang se khong chay tren Mac: cai lai cho dung may.
if [ -d node_modules/@img ] && ! ls node_modules/@img | grep -q sharp-darwin; then
  echo "node_modules dang la ban Windows, xoa de cai lai..."
  rm -rf node_modules
fi
npm install && npm run dist:mac && open dist
read -r -p "Xong. Bam Enter de dong..." _
