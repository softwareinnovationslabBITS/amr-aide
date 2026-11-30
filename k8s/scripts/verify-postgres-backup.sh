#!/usr/bin/env bash
set -Eeuo pipefail

if [[ $# -ne 2 ]]; then
  printf 'Usage: %s <database-app-label> <backup.dump>\n' "$0" >&2
  exit 2
fi
app="$1"
backup="$2"
namespace="${NAMESPACE:-amr-aide}"
case "$app" in
  iam-db|surveillance-analytics-db|clinical-analytics-db|talk-to-data-db|ingestion-db) ;;
  *) printf 'Unsupported database app label: %s\n' "$app" >&2; exit 2 ;;
esac
if [[ ! -s "$backup" ]]; then
  printf 'Backup is missing or empty: %s\n' "$backup" >&2
  exit 1
fi
if [[ -f "$backup.sha256" ]]; then
  sha256sum --check "$backup.sha256"
fi

pod="$(kubectl get pods -n "$namespace" -l "app=$app" -o jsonpath='{.items[0].metadata.name}')"
if [[ -z "$pod" ]]; then
  printf 'No running pod found for %s in namespace %s\n' "$app" "$namespace" >&2
  exit 1
fi

test_db="restore_verify_$(date -u +%H%M%S)_$$"
cleanup() {
  kubectl exec -n "$namespace" "$pod" -- sh -c 'dropdb --if-exists --username="$POSTGRES_USER" "$1"' sh "$test_db" >/dev/null 2>&1 || true
}
trap cleanup EXIT

kubectl exec -i -n "$namespace" "$pod" -- sh -c 'pg_restore --list' < "$backup" >/dev/null
kubectl exec -n "$namespace" "$pod" -- sh -c 'createdb --username="$POSTGRES_USER" "$1"' sh "$test_db"
kubectl exec -i -n "$namespace" "$pod" -- sh -c 'pg_restore --exit-on-error --no-owner --username="$POSTGRES_USER" --dbname="$1"' sh "$test_db" < "$backup"
restored_tables="$(kubectl exec -n "$namespace" "$pod" -- sh -c 'psql --no-psqlrc --set=ON_ERROR_STOP=1 --tuples-only --no-align --username="$POSTGRES_USER" --dbname="$1" --command="SELECT count(*) FROM information_schema.tables WHERE table_type = '\''BASE TABLE'\'' AND table_schema NOT IN ('\''pg_catalog'\'', '\''information_schema'\'')"' sh "$test_db")"
if [[ ! "$restored_tables" =~ ^[1-9][0-9]*$ ]]; then
  printf 'Restore verification found no user tables in the restored database %s\n' "$test_db" >&2
  exit 1
fi
printf 'Restore verification succeeded for %s (%s user tables restored)\n' "$backup" "$restored_tables"
