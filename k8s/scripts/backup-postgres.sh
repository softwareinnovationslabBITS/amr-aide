#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

namespace="${NAMESPACE:-amr-aide}"
backup_dir="${BACKUP_DIR:-./postgres-backups}"
backup_stamp="$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$backup_dir"
chmod 700 "$backup_dir"

for app in iam-db surveillance-analytics-db clinical-analytics-db talk-to-data-db ingestion-db; do
  pod="$(kubectl get pods -n "$namespace" -l "app=$app" -o jsonpath='{.items[0].metadata.name}')"
  if [[ -z "$pod" ]]; then
    printf 'No running pod found for %s in namespace %s\n' "$app" "$namespace" >&2
    exit 1
  fi

  output="$backup_dir/${app}-${backup_stamp}.dump"
  temporary="$backup_dir/.${app}-${backup_stamp}.dump.tmp.$$"
  if ! kubectl exec -n "$namespace" "$pod" -- sh -c 'pg_dump --format=custom --no-owner --username="$POSTGRES_USER" --dbname="$POSTGRES_DB"' > "$temporary"; then
    rm -f -- "$temporary"
    printf 'Database dump failed for %s; temporary output removed\n' "$app" >&2
    exit 1
  fi
  if [[ ! -s "$temporary" ]]; then
    rm -f -- "$temporary"
    printf 'Database dump was empty for %s; temporary output removed\n' "$app" >&2
    exit 1
  fi

  mv -- "$temporary" "$output"
  sha256sum "$output" > "$output.sha256"
  printf 'Wrote protected backup %s\n' "$output"
done
