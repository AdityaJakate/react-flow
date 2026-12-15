#!/usr/bin/env bash
# Restores a backup made by the backup service: ./restore.sh backups/rbisimplify-20261215-0200.sql.gz
set -euo pipefail
cd "$(dirname "$0")"
file=${1:?Give the backup file, for example backups/rbisimplify-20261215-0200.sql.gz}
[ -f "$file" ] || { echo "No such file: $file" >&2; exit 1; }
read -r -p "This replaces all data in the database with $file. Type yes to go on: " ok
[ "$ok" = "yes" ] || { echo "Stopped."; exit 1; }
docker compose stop api
docker compose exec -T db psql -U rbi -d postgres -c "DROP DATABASE IF EXISTS rbisimplify;" -c "CREATE DATABASE rbisimplify OWNER rbi;"
gunzip -c "$file" | docker compose exec -T db psql -q -U rbi -d rbisimplify
docker compose start api
echo "Restored from $file."
