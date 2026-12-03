#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$ROOT"
command -v mvn >/dev/null 2>&1 || { echo 'Maven 3.9+ is required' >&2; exit 127; }
command -v python3 >/dev/null 2>&1 || { echo 'Python 3 is required' >&2; exit 127; }
echo '[1/2] Running Java/Spring Boot tests'
mvn --batch-mode clean test
echo '[2/2] Running contextual evaluator tests'
python3 -m pip install -r contextual-evaluator/requirements.txt
(cd contextual-evaluator && python3 -m pytest -q)
echo 'Verification suite completed.'
