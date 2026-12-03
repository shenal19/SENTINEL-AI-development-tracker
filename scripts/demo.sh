#!/usr/bin/env sh
set -eu
BASE_URL="${SENTINEL_URL:-http://localhost:8080}"
FILE="$(dirname "$0")/../sample-data/events.jsonl"
while IFS= read -r event; do
  [ -z "$event" ] && continue
  curl --fail-with-body --silent --show-error \
    -H 'Content-Type: application/json' \
    -X POST "$BASE_URL/api/v1/calls/evaluate" \
    --data "$event"
  printf '\n'
done < "$FILE"
