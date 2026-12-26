#!/usr/bin/env bash
set -euo pipefail
# Run from repo root.
ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"
GOOD_MAIN_SHA="158298683371bbc199c74fb637c2f71cf1dc3c83"

echo "==> Restoring MainActivity.kt from known-good commit if broken..."
if ! grep -q "class MainActivity" app/src/main/java/com/wadetector/app/MainActivity.kt 2>/dev/null; then
  git checkout "$GOOD_MAIN_SHA" -- app/src/main/java/com/wadetector/app/MainActivity.kt
fi

echo "==> Applying MainActivity password-login patch..."
patch -p1 < patches/MainActivity.password-login.patch

if [ -f patches/index.html.auth-login.patch ]; then
  echo "==> Applying index.html auth UX patch..."
  patch -p1 < patches/index.html.auth-login.patch || true
fi

echo "==> Done. Review with: git diff && git status"
