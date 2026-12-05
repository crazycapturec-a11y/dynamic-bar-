#!/usr/bin/env bash
# Creates the release signing key and stores it as GitHub Actions secrets, so
# every CI build is signed with the same key and installs over the previous one.
#
# Needs: keytool (comes with any JDK 17), and the GitHub CLI logged in as a repo
# admin (`gh auth login`). Run it once, from the repository root.
#
# KEEP a backup of the generated .jks file and the passwords (a password
# manager is ideal). If the key is lost, users must uninstall to update.
set -euo pipefail

keystore="${1:-island-release.jks}"
alias_name="island"

if [ -e "$keystore" ]; then
  echo "$keystore already exists; refusing to overwrite it." >&2
  exit 1
fi

password="$(openssl rand -base64 24 | tr -d '/+=' | cut -c1-24)"

keytool -genkeypair -v \
  -keystore "$keystore" -storetype PKCS12 \
  -alias "$alias_name" -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$password" -keypass "$password" \
  -dname "CN=Island, O=Liquid Glass Suite"

base64 < "$keystore" | tr -d '\n' | gh secret set SIGNING_KEYSTORE_BASE64
printf '%s' "$password" | gh secret set SIGNING_STORE_PASSWORD
printf '%s' "$password" | gh secret set SIGNING_KEY_PASSWORD
printf '%s' "$alias_name" | gh secret set SIGNING_KEY_ALIAS

echo
echo "Secrets set. Back up these two things somewhere safe, then delete the local copy:"
echo "  keystore: $keystore"
echo "  password: $password"
