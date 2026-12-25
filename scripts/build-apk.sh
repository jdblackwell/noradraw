#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for program in java keytool gradle; do
  command -v "$program" >/dev/null || { echo "Missing $program. See README.md for build prerequisites." >&2; exit 1; }
done
key_dir="${XDG_DATA_HOME:-$HOME/.local/share}/noradraw"
export NORA_KEYSTORE="${NORA_KEYSTORE:-$key_dir/family.jks}"
if [[ -z "${NORA_STORE_PASSWORD:-}" ]]; then
  read -r -s -p "Family signing password (at least six characters): " NORA_STORE_PASSWORD
  echo
  export NORA_STORE_PASSWORD
fi
if [[ ! -f "$NORA_KEYSTORE" ]]; then
  (umask 077
   mkdir -p "$(dirname "$NORA_KEYSTORE")"
   keytool -genkeypair -keystore "$NORA_KEYSTORE" -storetype PKCS12 -alias noradraw \
     -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=NoraDraw Family" \
     -storepass:env NORA_STORE_PASSWORD -keypass:env NORA_STORE_PASSWORD)
fi
gradle --console=plain :app:assembleRelease
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk dist/NoraDraw.apk
echo "Family APK: dist/NoraDraw.apk"
