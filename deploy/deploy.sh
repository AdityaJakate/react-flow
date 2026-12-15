#!/usr/bin/env bash
# Builds and starts RBI Simplify. Safe to run again after a git pull.
set -euo pipefail
cd "$(dirname "$0")"

if ! docker compose version >/dev/null 2>&1; then
  echo "Docker Compose v2 is needed. Install Docker first: https://docs.docker.com/engine/install/" >&2
  exit 1
fi

if [ ! -f .env ]; then
  rnd() { head -c 512 /dev/urandom | LC_ALL=C tr -dc 'A-Za-z0-9' | cut -c1-24; }
  db=$(rnd); admin=$(rnd)
  awk -v db="$db" -v admin="$admin" '
    /^DB_PASSWORD=/ { print "DB_PASSWORD=" db; next }
    /^ADMIN_PASSWORD=/ { print "ADMIN_PASSWORD=" admin; next }
    { print }' .env.example > .env
  chmod 600 .env
  echo "Created .env with new passwords. Admin login: admin / $admin"
  echo "The password is also kept in deploy/.env."
fi

mkdir -p backups
profile=()
if grep -q '^HTTPS=true' .env; then profile=(--profile https); fi

# Postgres sets the password only when its volume is first created. If .env was made again later, or the
# volume is left from an earlier install, the API would be locked out, so set it to the one in .env each time.
docker compose "${profile[@]}" up -d --wait db
docker compose exec -T db sh -c 'printf "%s\n" "ALTER USER rbi PASSWORD :'\''pw'\'';" | psql -q -U rbi -d postgres -v ON_ERROR_STOP=1 -v pw="$POSTGRES_PASSWORD"'

docker compose "${profile[@]}" up -d --build

port=$(grep -E '^HTTP_PORT=' .env | cut -d= -f2 || true); port=${port:-80}
echo -n "Waiting for the site to start"
for _ in $(seq 1 60); do
  if curl -fs "http://localhost:${port}/api/meta" >/dev/null 2>&1; then
    echo; echo "RBI Simplify is up at http://localhost:${port}  (admin at /admin)"; exit 0
  fi
  echo -n "."; sleep 3
done
echo; echo "The site did not answer yet. Check: docker compose logs api" >&2
exit 1
