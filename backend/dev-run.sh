#!/usr/bin/env bash
# Runs the API for dev mode inside the api container of docker-compose.dev.yml. Not used in production.
# It compiles once, starts the app from target/classes with the dev profile, then checks src/main every
# 2 seconds (polling, since file events don't cross every Docker mount). After a good compile it touches
# the devtools trigger file, and the app restarts in a few seconds. A change to pom.xml restarts the container,
# which loads the new packages.
set -euo pipefail
cd "$(dirname "$0")"

CLASSPATH_FILE=target/dev-classpath.txt
TRIGGER=target/classes/.reloadtrigger
STAMP=target/.dev-stamp

echo "Compiling the API. The first start downloads packages and takes a few minutes."
mvn -B -q compile dependency:build-classpath -Dmdep.includeScope=runtime -Dmdep.outputFile="$CLASSPATH_FILE"
touch "$STAMP" "$TRIGGER"

java ${JAVA_OPTS:-} -cp "target/classes:$(cat "$CLASSPATH_FILE")" com.eqomply.rbisimplify.RbiSimplifyApplication &
app=$!
trap 'kill -TERM "$app" 2>/dev/null; wait "$app" || true; exit 0' TERM INT

changed_since_stamp() { find "$@" -newer "$STAMP" -type f -print -quit 2>/dev/null; }

while kill -0 "$app" 2>/dev/null; do
  sleep 2
  if [ -n "$(changed_since_stamp pom.xml)" ]; then
    echo "pom.xml changed. Restarting the API container to load the new packages."
    kill -TERM "$app"; wait "$app" || true
    exit 1
  fi
  file=$(changed_since_stamp src/main)
  [ -z "$file" ] && continue
  # Stamp first, so a file saved during the compile is picked up on the next pass.
  touch "$STAMP"
  echo "Changed: ${file#src/main/}. Recompiling."
  if mvn -o -B -q compile; then
    touch "$TRIGGER"
  else
    echo "Compile failed. The API keeps running the last good build; fix the error and save again."
  fi
done

wait "$app"
