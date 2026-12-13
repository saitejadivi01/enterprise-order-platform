#!/usr/bin/env bash
set -euo pipefail
: "${DEMO_PASSWORD:?Export DEMO_PASSWORD first}"
base=${BASE_URL:-http://localhost:8080}
key="smoke-$(date +%s)-$$"
headers=$(mktemp); body=$(mktemp)
trap 'rm -f "$headers" "$body"' EXIT
curl -fsS "$base/actuator/health"; echo
curl -fsS -D "$headers" -o "$body" -u "demo:$DEMO_PASSWORD" -H "Idempotency-Key: $key" -H 'Content-Type: application/json' -d '{"sku":"LAPTOP-001","quantity":1}' "$base/api/v1/orders"
cat "$body"; echo
location=$(awk 'tolower($1)=="location:" {gsub(/\r/,"",$2); print $2}' "$headers")
test -n "$location"
curl -fsS -u "demo:$DEMO_PASSWORD" -H "Idempotency-Key: $key" -H 'Content-Type: application/json' -d '{"sku":"LAPTOP-001","quantity":1}' "$base/api/v1/orders"; echo
curl -fsS -u "demo:$DEMO_PASSWORD" -X POST "$base$location/cancel"; echo
