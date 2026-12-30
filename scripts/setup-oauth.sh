#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

OUT="work/oauth.properties"
mkdir -p work

echo "Create ONE Reddit 'script' app at https://www.reddit.com/prefs/apps"
echo "(type: script, redirect URI: http://localhost:8080), then paste its credentials."
echo "The file $OUT is gitignored and embedded into the APK at build time so end users"
echo "need zero setup: install the APK and sign in with email/username and password."
echo

read -r -p "Client ID: " CLIENT_ID
read -r -s -p "Client secret: " CLIENT_SECRET
echo

if [[ -z "$CLIENT_ID" || -z "$CLIENT_SECRET" ]]; then
  echo "Both values are required." >&2
  exit 1
fi

printf 'script_client_id=%s\nscript_client_secret=%s\n' "$CLIENT_ID" "$CLIENT_SECRET" > "$OUT"
chmod 600 "$OUT"
echo "Saved $OUT (gitignored). Run ./scripts/build-patched.sh to bake it into the APK."
