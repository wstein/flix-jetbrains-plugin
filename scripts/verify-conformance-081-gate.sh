#!/usr/bin/env bash
# Fault-inject the published 0.81 gate after generating fresh PSI projections.
set -euo pipefail
RUNNER="${1:?usage: verify-conformance-081-gate.sh RUNNER_JAR}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SPEC="$ROOT/conformance081/build/flix-spec/spec"
ACTUAL="$ROOT/language/build/flix-spec-projection-081"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
cp -R "$ACTUAL" "$WORK/actual"
cp "$ROOT/language/src/test/resources/conformance/accepted-081.json" "$WORK/original.json"
cp "$WORK/original.json" "$WORK/accepted.json"
run() {
  java -jar "$RUNNER" --spec-root "$SPEC" --source-root "$SPEC" \
    --actual "$WORK/actual" --map "$ROOT/language/src/test/resources/conformance/projection-map.json" \
    --accepted "$WORK/accepted.json" --baseline 4 --recovery-baseline 4 \
    --depth-floor 63 --recovery-depth-floor 65 --report "$WORK/report.json"
}
expect_exit() {
  local expected="$1" status=0
  run > "$WORK/run.log" 2>&1 || status=$?
  if [ "$status" -ne "$expected" ]; then
    cat "$WORK/run.log" >&2
    echo "Expected exit $expected, got $status" >&2
    exit 1
  fi
}
expect_exit 0
jq '.lanes.recovery_conformance[0] = "not-the-reported-difference"' "$WORK/original.json" > "$WORK/accepted.json"
expect_exit 1
grep -q 'not in the accepted set' "$WORK/run.log"
jq '.fixtureRevision = "stale"' "$WORK/original.json" > "$WORK/accepted.json"
expect_exit 2
grep -q 'fixture revision' "$WORK/run.log"
cp "$WORK/original.json" "$WORK/accepted.json"
jq 'walk(if type == "object" and has("token") then .text = "" else . end)' \
  "$ACTUAL/hello.json" > "$WORK/actual/hello.json"
expect_exit 1
grep -q 'source invariants failed' "$WORK/run.log"
cp "$ACTUAL/hello.json" "$WORK/actual/hello.json"
rm "$WORK/actual/hello.json"
expect_exit 1
grep -q 'had no consumer output' "$WORK/run.log"
echo 'OK: 0.81 gate rejects unreviewed identities, stale revisions, lost tokens and missing fixtures'
