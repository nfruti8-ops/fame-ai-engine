#!/usr/bin/env bash
# Suite completa en paralelo. Integración y seguridad usan bases y Redis DISTINTOS: comparten cola de trabajos
# si apuntan a la misma base, y un worker de una suite se llevaría los turnos de la otra.
set -u
cd "$(dirname "$0")/.."
A=${FAME_TEST_DATABASE_URL:-postgresql+asyncpg://fame:fame_dev_only@127.0.0.1:5432/fame_test}
B=${FAME_TEST_DATABASE_URL_B:-postgresql+asyncpg://fame:fame_dev_only@127.0.0.1:5432/fame_test_b}
R=${FAME_TEST_REDIS_HOST:-redis://127.0.0.1:6379}
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
.venv/bin/pytest tests/unit -q > "$T/unit" 2>&1 & p1=$!
FAME_TEST_DATABASE_URL=$A FAME_TEST_REDIS_URL=$R/1 .venv/bin/pytest tests/integration -q > "$T/integration" 2>&1 & p2=$!
FAME_TEST_DATABASE_URL=$B FAME_TEST_REDIS_URL=$R/3 .venv/bin/pytest tests/security -q > "$T/security" 2>&1 & p3=$!
rc=0
wait $p1 || rc=1; wait $p2 || rc=1; wait $p3 || rc=1
for s in unit integration security; do echo "== $s"; tail -n "${TAIL:-25}" "$T/$s"; done
exit $rc
