#!/usr/bin/env bash
set -euo pipefail
BASE="${1:-${METADETECT_AUTH_API_BASE_URL:-}}"
if [ -z "$BASE" ]; then
  echo "Usage: $0 https://your-project.vercel.app"
  exit 1
fi
BASE="${BASE%/}"
pass=0; fail=0
check() {
  local name="$1" expect="$2" code="$3" body="$4"
  if printf '%s' "$code" | grep -Eq "$expect"; then
    echo "OK  $name ($code)"; pass=$((pass+1))
  else
    echo "FAIL $name (got $code, want $expect)"; echo "     body: $body"; fail=$((fail+1))
  fi
}
echo "== Health =="
code=$(curl -sS -o /tmp/md_health.json -w '%{http_code}' "$BASE/api/health" || true)
body=$(cat /tmp/md_health.json 2>/dev/null || true)
check "GET /api/health" '200|503' "$code" "$body"
echo "$body" | head -c 400; echo
echo "== Nonce =="
code=$(curl -sS -o /tmp/md_nonce.json -w '%{http_code}' -X POST "$BASE/api/auth/nonce" -H 'Content-Type: application/json' -d '{}' || true)
body=$(cat /tmp/md_nonce.json 2>/dev/null || true)
check "POST /api/auth/nonce" '200|429|503' "$code" "$body"
echo "== Me without token =="
code=$(curl -sS -o /tmp/md_me.json -w '%{http_code}' "$BASE/api/auth/me" || true)
body=$(cat /tmp/md_me.json 2>/dev/null || true)
check "GET /api/auth/me" '401|503' "$code" "$body"
echo "== Login invalid =="
code=$(curl -sS -o /tmp/md_login.json -w '%{http_code}' -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' -d '{"login":"x","password":"short"}' || true)
body=$(cat /tmp/md_login.json 2>/dev/null || true)
check "POST /api/auth/login" '400|401|429|503' "$code" "$body"
echo "Passed: $pass  Failed: $fail"
[ "$fail" -eq 0 ]
