#!/bin/bash
# Installs (or updates to) the newest Island for Mac:
#   curl -fsSL https://raw.githubusercontent.com/crazycapturec-a11y/dynamic-bar-/main/mac/install.sh | bash
set -euo pipefail
repo="crazycapturec-a11y/dynamic-bar-"

echo "Closing Island if it's running…"
pkill -x Island 2>/dev/null || true
sleep 1
pkill -9 -x Island 2>/dev/null || true

echo "Finding the newest Mac version…"
version=$(curl -fsSL "https://api.github.com/repos/${repo}/releases?per_page=50" \
  | grep -o '"tag_name": *"mac-v[^"]*"' \
  | sed 's/.*"mac-v\([^"]*\)"/\1/' \
  | sort -t. -k1,1n -k2,2n -k3,3n | tail -1 || true)
tag="mac-v${version}"
if [ -z "$version" ]; then
  echo "Couldn't find a Mac release. Check your internet connection and try again."
  exit 1
fi
echo "Downloading ${tag}…"
curl -fL --progress-bar -o /tmp/Island.zip "https://github.com/${repo}/releases/download/${tag}/Island-mac.zip"
curl -fsSL -o /tmp/Island.zip.sha256 "https://github.com/${repo}/releases/download/${tag}/Island-mac.zip.sha256"

# The checksum is published with the release: refuse a download that does not
# match before replacing an app in /Applications.
expected=$(tr -d '[:space:]' < /tmp/Island.zip.sha256 | tr 'A-F' 'a-f')
actual=$(shasum -a 256 /tmp/Island.zip | awk '{print $1}')
if [ -z "$expected" ] || [ "$expected" != "$actual" ]; then
  echo "The download did not match its published checksum; nothing was installed."
  rm -f /tmp/Island.zip /tmp/Island.zip.sha256
  exit 1
fi

echo "Installing into Applications…"
rm -rf /Applications/Island.app
ditto -x -k /tmp/Island.zip /Applications
xattr -cr /Applications/Island.app 2>/dev/null || true
rm -f /tmp/Island.zip /tmp/Island.zip.sha256

open /Applications/Island.app
echo "Done: Island ${tag#mac-v} is running."
