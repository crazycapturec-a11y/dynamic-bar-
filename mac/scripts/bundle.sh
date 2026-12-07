#!/bin/bash
# Builds Island.app (Apple Silicon + Intel), ad-hoc signs it and zips it to
# dist/Island-mac.zip. Run on a Mac with Xcode 15 or newer.
set -euo pipefail
cd "$(dirname "$0")/.."
VERSION=$(tr -d '[:space:]' < VERSION)

swift build -c release --arch arm64 --arch x86_64
BIN_DIR=$(swift build -c release --arch arm64 --arch x86_64 --show-bin-path)

APP=dist/Island.app
rm -rf dist
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp "$BIN_DIR/Island" "$APP/Contents/MacOS/Island"
sed "s/__VERSION__/${VERSION}/g" Support/Info.plist > "$APP/Contents/Info.plist"
printf 'APPL????' > "$APP/Contents/PkgInfo"

if [ -f Support/AppIcon.png ]; then
  swift scripts/make_icon.swift Support/AppIcon.png dist/icon-1024.png
  ICONSET=dist/AppIcon.iconset
  mkdir -p "$ICONSET"
  for size in 16 32 128 256 512; do
    sips -z $size $size dist/icon-1024.png --out "$ICONSET/icon_${size}x${size}.png" > /dev/null
    double=$((size * 2))
    sips -z $double $double dist/icon-1024.png --out "$ICONSET/icon_${size}x${size}@2x.png" > /dev/null
  done
  iconutil -c icns "$ICONSET" -o "$APP/Contents/Resources/AppIcon.icns"
  rm -rf "$ICONSET" dist/icon-1024.png
fi

codesign --force --deep --sign - "$APP"
ditto -c -k --keepParent "$APP" dist/Island-mac.zip
# Published next to the zip: install.sh and the in-app updater check this
# checksum before replacing the app, so a corrupted or substituted download is
# refused instead of installed.
shasum -a 256 dist/Island-mac.zip | awk '{print $1}' > dist/Island-mac.zip.sha256
echo "Built $APP ($VERSION)"
