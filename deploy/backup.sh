#!/bin/sh
# Runs inside the backup container: one gzipped pg_dump a day, old dumps cleared out after $KEEP days.
while true; do
  f="/backups/rbisimplify-$(date +%Y%m%d-%H%M).sql.gz"
  if pg_dump -h db -U rbi rbisimplify | gzip > "$f"; then
    echo "backup written $f"
  else
    echo "backup failed" >&2
  fi
  find /backups -name 'rbisimplify-*.sql.gz' -mtime +"${KEEP:-14}" -exec rm -f {} \;
  sleep 86400
done
