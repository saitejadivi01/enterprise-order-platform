#!/usr/bin/env bash
set -euo pipefail
# Safe to rerun: existing inventory is never reset.
docker compose exec -T db psql -v ON_ERROR_STOP=1 -U orders -d orders <<'SQL'
INSERT INTO inventory(sku,available) VALUES ('LAPTOP-001',20),('MONITOR-001',50),('KEYBOARD-001',100) ON CONFLICT DO NOTHING;
SQL
