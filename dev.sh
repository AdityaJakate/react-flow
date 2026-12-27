#!/usr/bin/env bash
# Dev mode: the database, the API and the website in Docker, with code changes picked up as you save.
#   ./dev.sh         start (or reconnect to) the stack, wait until it's ready, then follow the logs
#   ./dev.sh stop    stop everything, data kept
#   ./dev.sh reset   start again with an empty database
set -euo pipefail
cd "$(dirname "$0")"

COMPOSE=(docker compose -f docker-compose.dev.yml)
PROJECT=rbi-simplify-dev
DB_PORT=${DEV_DB_PORT:-5432}
API_PORT=${DEV_API_PORT:-8080}
WEB_PORT=${DEV_WEB_PORT:-5173}
WAIT_SECONDS=${DEV_WAIT_SECONDS:-1200}

fail() { echo "$*" >&2; exit 1; }

MIN_COMPOSE=2.24.0

require_docker() {
  local version
  version=$(docker compose version --short 2>/dev/null) \
    || fail "Docker Compose $MIN_COMPOSE or later is needed. Install Docker first: https://docs.docker.com/get-docker/"
  version=${version#v}
  if [ "$(printf '%s\n%s\n' "$MIN_COMPOSE" "$version" | sort -V | head -n1)" != "$MIN_COMPOSE" ]; then
    fail "Docker Compose $MIN_COMPOSE or later is needed; this machine has $version. Update Docker and run ./dev.sh again."
  fi
  docker info >/dev/null 2>&1 || fail "Docker isn't running. Start it and run ./dev.sh again."
}

# A setting from dev.env, the file the api container reads, or the default when it isn't set there.
dev_env() {
  local key=$1 default=$2 value=""
  [ -f dev.env ] && value=$(sed -n "s/^[[:space:]]*$key[[:space:]]*=[[:space:]]*//p" dev.env | tail -n1)
  value=${value%$'\r'}
  value=${value#[\"\']}; value=${value%[\"\']}
  echo "${value:-$default}"
}

# True when something answers on the port on this machine.
port_answers() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }

service_running() { [ -n "$("${COMPOSE[@]}" ps --status running -q "$1" 2>/dev/null)" ]; }

# A port held by this stack's own container is fine; anything else holding it would make Docker fail later.
require_free_port() {
  local service=$1 port=$2
  if ! service_running "$service" && port_answers "$port"; then fail "Port $port is in use. Free it and run ./dev.sh again."; fi
}

# healthy, starting or unhealthy, from the service's Docker health check.
health() {
  local id
  id=$("${COMPOSE[@]}" ps -q "$1")
  [ -n "$id" ] && docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{end}}' "$id" 2>/dev/null
}

wait_until_ready() {
  local waited=0 service
  until [ "$(health api)" = "healthy" ] && [ "$(health web)" = "healthy" ]; do
    for service in api web; do
      if [ "$(health "$service")" = "unhealthy" ]; then
        "${COMPOSE[@]}" logs --tail 40 "$service" >&2
        fail "The $service service didn't start. Its last log lines are above."
      fi
    done
    if [ "$waited" -ge "$WAIT_SECONDS" ]; then
      "${COMPOSE[@]}" logs --tail 40 api web >&2
      fail "The stack wasn't ready after $((WAIT_SECONDS / 60)) minutes. The last log lines are above."
    fi
    sleep 5; waited=$((waited + 5))
  done
}

print_ready() {
  local user password
  user=$(dev_env ADMIN_USERNAME admin)
  password=$(dev_env ADMIN_PASSWORD dev)
  cat <<EOF

Ready.
  Website   http://localhost:$WEB_PORT
  Admin     http://localhost:$WEB_PORT/admin   sign in as $user / $password
  API       http://localhost:$API_PORT
  Database  localhost:$DB_PORT   rbisimplify / rbi / rbi

Java changes restart the API by themselves. Website changes show at once.
Scheduled jobs are off, so nothing calls RBI's site or spends AI credits.
To run one, open Admin > Scheduled jobs and press Run now.

Logs follow. Ctrl+C stops following; the stack keeps running.
  ./dev.sh stop    stop everything, data kept
  ./dev.sh reset   start again with an empty database
EOF
}

start() {
  require_free_port db "$DB_PORT"
  require_free_port api "$API_PORT"
  require_free_port web "$WEB_PORT"
  cat <<EOF
RBI Simplify dev mode

Starting the database, the API and the website.
The first start downloads packages and takes a few minutes.
EOF
  "${COMPOSE[@]}" up -d --quiet-pull
  wait_until_ready
  print_ready
  exec "${COMPOSE[@]}" logs -f --tail 20 api web
}

stop() {
  "${COMPOSE[@]}" stop
  echo "Stopped. Your data is kept; ./dev.sh starts it again."
}

# Removes only the database's volume, so packages already downloaded stay and the next start is quick.
reset() {
  "${COMPOSE[@]}" down --remove-orphans
  docker volume rm -f "${PROJECT}_pgdata" >/dev/null
  echo "The database is empty again."
  start
}

require_docker
case "${1:-start}" in
  start) start ;;
  stop) stop ;;
  reset) reset ;;
  *) fail "Usage: ./dev.sh [stop|reset]" ;;
esac
