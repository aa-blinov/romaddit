#!/usr/bin/env bash
# Serve the bilingual landing page locally on http://127.0.0.1:8000.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PORT="${1:-8000}"
if command -v uv >/dev/null 2>&1; then
  exec uv run python -m http.server "$PORT" --bind 127.0.0.1 --directory "$ROOT/site"
else
  exec python3 -m http.server "$PORT" --bind 127.0.0.1 --directory "$ROOT/site"
fi
