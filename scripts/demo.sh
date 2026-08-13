#!/usr/bin/env bash
set -euo pipefail

# Requires curl and either jq or Python 3. This script uses only synthetic files in examples/.
# Docker Compose reads .env automatically, so load the same local-only values for this script.
# Existing environment variables remain useful when .env is deliberately absent.
if [[ -f .env ]]; then
  set -a
  # shellcheck disable=SC1091
  source .env
  set +a
fi

base_url="${RECONFORGE_BASE_URL:-http://localhost:8080}"
admin_password="${RECONFORGE_LOCAL_ADMIN_PASSWORD:-ChangeMe123!}"
analyst_password="${RECONFORGE_LOCAL_ANALYST_PASSWORD:-ChangeMe123!}"

if command -v jq >/dev/null 2>&1; then
  json_get() {
    jq -r --arg path "$1" \
      'reduce ($path | split("/")[] | select(length > 0)) as $part
       (.;
        if ($part | test("^[0-9]+$")) then .[$part | tonumber] else .[$part] end)'
  }
  json_pretty() { jq .; }
  json_event_types() { jq -r '.content[] | .eventType'; }
else
  python_command=""
  for candidate in python python3; do
    if command -v "${candidate}" >/dev/null 2>&1 \
      && "${candidate}" -c 'import json' >/dev/null 2>&1; then
      python_command="${candidate}"
      break
    fi
  done

  if [[ -z "${python_command}" ]]; then
    echo "The demo requires curl and either jq or Python 3." >&2
    echo "On Git Bash, install jq with: pacman -S mingw-w64-x86_64-jq" >&2
    exit 1
  fi

  json_get() {
    "$python_command" -c '
import json
import sys

value = json.load(sys.stdin)
for part in sys.argv[1].split("/"):
    if part:
        value = value[int(part)] if part.isdigit() else value[part]
print(json.dumps(value, separators=(",", ":")) if isinstance(value, (dict, list)) else value)
' "$1"
  }
  json_pretty() { "$python_command" -m json.tool; }
  json_event_types() {
    "$python_command" -c 'import json, sys; print(*(item["eventType"] for item in json.load(sys.stdin)["content"]), sep="\n")'
  }
fi

until curl --silent --fail "${base_url}/actuator/health" >/dev/null; do
  sleep 2
done

login() {
  local response
  response="$(curl --silent --show-error --fail-with-body -X POST "${base_url}/api/auth/login" \
    -H 'Content-Type: application/json' \
    --data "{\"email\":\"$1\",\"password\":\"$2\"}")" || return
  printf '%s' "${response}" | json_get accessToken
}

admin_token="$(login admin@reconforge.local "${admin_password}")"
analyst_token="$(login analyst@reconforge.local "${analyst_password}")"

upload() {
  local response
  response="$(curl --silent --show-error --fail-with-body -X POST "${base_url}/api/imports" \
    -H "Authorization: Bearer ${analyst_token}" \
    -F "file=@$1;type=text/csv" \
    -F "sourceType=$2" \
    -F "mapping=$3")" || return
  printf '%s' "${response}" | json_get id
}

wait_for_import() {
  local import_id="$1"
  local response status
  while true; do
    response="$(curl --silent --show-error --fail-with-body "${base_url}/api/imports/${import_id}/progress" \
      -H "Authorization: Bearer ${analyst_token}")"
    status="$(printf '%s' "${response}" | json_get status)"
    case "${status}" in
      IMPORTED)
        printf '%s' "${response}" | json_pretty
        return
        ;;
      FAILED)
        printf '%s' "${response}" | json_pretty >&2
        echo "Import ${import_id} failed; inspect its progress before retrying." >&2
        return 1
        ;;
    esac
    sleep 1
  done
}

wait_for_reconciliation() {
  local job_id="$1"
  local response status
  while true; do
    response="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-jobs/${job_id}" \
      -H "Authorization: Bearer ${analyst_token}")"
    status="$(printf '%s' "${response}" | json_get status)"
    case "${status}" in
      COMPLETED) return ;;
      FAILED)
        printf '%s' "${response}" | json_pretty >&2
        echo "Reconciliation ${job_id} failed; inspect the job before retrying." >&2
        return 1
        ;;
    esac
    sleep 1
  done
}

internal_import="$(upload examples/internal-demo.csv INTERNAL canonical-internal)"
external_import="$(upload examples/external-demo.csv EXTERNAL canonical-external)"

for import_id in "${internal_import}" "${external_import}"; do
  curl --silent --show-error --fail-with-body -X POST "${base_url}/api/imports/${import_id}/start" \
    -H "Authorization: Bearer ${analyst_token}" >/dev/null
  wait_for_import "${import_id}"
done

rule="$(curl --silent --show-error --fail-with-body -X POST "${base_url}/api/matching-rules" \
  -H "Authorization: Bearer ${admin_token}" \
  -H 'Content-Type: application/json' \
  --data '{"name":"demo-rule","dateToleranceDays":1,"amountTolerance":0,"idWeight":40,"referenceWeight":30,"amountWeight":20,"dateWeight":10,"probableThreshold":75}')"
snapshot_id="$(printf '%s' "${rule}" | json_get matchingRuleSnapshotId)"

reconciliation_job="$(curl --silent --show-error --fail-with-body -X POST "${base_url}/api/reconciliation-jobs" \
  -H "Authorization: Bearer ${analyst_token}" \
  -H 'Content-Type: application/json' \
  --data "{\"internalImportBatchId\":\"${internal_import}\",\"externalImportBatchId\":\"${external_import}\",\"matchingRuleSnapshotId\":\"${snapshot_id}\",\"allowRerun\":false}" \
  | json_get reconciliationJobId)"

wait_for_reconciliation "${reconciliation_job}"

internal_result="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results?reconciliationJobId=${reconciliation_job}&status=UNMATCHED_INTERNAL" -H "Authorization: Bearer ${analyst_token}" | json_get content/0/id)"
external_result="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results?reconciliationJobId=${reconciliation_job}&status=UNMATCHED_EXTERNAL" -H "Authorization: Bearer ${analyst_token}" | json_get content/0/id)"
internal_detail="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results/${internal_result}" -H "Authorization: Bearer ${analyst_token}")"
external_detail="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results/${external_result}" -H "Authorization: Bearer ${analyst_token}")"
internal_transaction="$(printf '%s' "${internal_detail}" | json_get internalTransaction/id)"
external_transaction="$(printf '%s' "${external_detail}" | json_get externalTransaction/id)"

curl --silent --show-error --fail-with-body -X POST "${base_url}/api/reconciliation-results/${internal_result}/manual-link" \
  -H "Authorization: Bearer ${analyst_token}" -H 'Content-Type: application/json' \
  --data "{\"internalTransactionId\":\"${internal_transaction}\",\"externalTransactionId\":\"${external_transaction}\",\"note\":\"Synthetic demonstration link\",\"expectedVersion\":0}" >/dev/null
curl --silent --show-error --fail-with-body -X POST "${base_url}/api/reconciliation-results/${internal_result}/resolve" \
  -H "Authorization: Bearer ${analyst_token}" -H 'Content-Type: application/json' \
  --data '{"note":"Synthetic demonstration resolved","expectedVersion":0}' >/dev/null

curl --silent --show-error --fail-with-body "${base_url}/api/reports/reconciliation/${reconciliation_job}/summary" \
  -H "Authorization: Bearer ${analyst_token}" | json_pretty
curl --silent --show-error --fail-with-body "${base_url}/api/reports/reconciliation/${reconciliation_job}/export" \
  -H "Authorization: Bearer ${analyst_token}" -o reconciliation-demo.csv
curl --silent --show-error --fail-with-body "${base_url}/api/audit-events?size=100" \
  -H "Authorization: Bearer ${admin_token}" | json_event_types

echo "Demo complete. Report written to reconciliation-demo.csv for job ${reconciliation_job}."
