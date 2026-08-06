#!/usr/bin/env bash
set -euo pipefail

# Requires curl and jq. This script uses only the synthetic files in examples/.
base_url="${RECONFORGE_BASE_URL:-http://localhost:8080}"
admin_password="${RECONFORGE_LOCAL_ADMIN_PASSWORD:-ChangeMe123!}"
analyst_password="${RECONFORGE_LOCAL_ANALYST_PASSWORD:-ChangeMe123!}"

until curl --silent --fail "${base_url}/actuator/health" >/dev/null; do
  sleep 2
done

login() {
  curl --silent --show-error --fail-with-body -X POST "${base_url}/api/auth/login" \
    -H 'Content-Type: application/json' \
    --data "{\"email\":\"$1\",\"password\":\"$2\"}" | jq -r '.accessToken'
}

admin_token="$(login admin@reconforge.local "${admin_password}")"
analyst_token="$(login analyst@reconforge.local "${analyst_password}")"

upload() {
  curl --silent --show-error --fail-with-body -X POST "${base_url}/api/imports" \
    -H "Authorization: Bearer ${analyst_token}" \
    -F "file=@$1;type=text/csv" \
    -F "sourceType=$2" \
    -F "mapping=$3" | jq -r '.id'
}

internal_import="$(upload examples/internal-demo.csv INTERNAL canonical-internal)"
external_import="$(upload examples/external-demo.csv EXTERNAL canonical-external)"

for import_id in "${internal_import}" "${external_import}"; do
  curl --silent --show-error --fail-with-body -X POST "${base_url}/api/imports/${import_id}/start" \
    -H "Authorization: Bearer ${analyst_token}" >/dev/null
  curl --silent --show-error --fail-with-body "${base_url}/api/imports/${import_id}/progress" \
    -H "Authorization: Bearer ${analyst_token}" | jq .
done

rule="$(curl --silent --show-error --fail-with-body -X POST "${base_url}/api/matching-rules" \
  -H "Authorization: Bearer ${admin_token}" \
  -H 'Content-Type: application/json' \
  --data '{"name":"demo-rule","dateToleranceDays":1,"amountTolerance":0,"idWeight":40,"referenceWeight":30,"amountWeight":20,"dateWeight":10,"probableThreshold":75}')"
snapshot_id="$(jq -r '.matchingRuleSnapshotId' <<<"${rule}")"

reconciliation_job="$(curl --silent --show-error --fail-with-body -X POST "${base_url}/api/reconciliation-jobs" \
  -H "Authorization: Bearer ${analyst_token}" \
  -H 'Content-Type: application/json' \
  --data "{\"internalImportBatchId\":\"${internal_import}\",\"externalImportBatchId\":\"${external_import}\",\"matchingRuleSnapshotId\":\"${snapshot_id}\",\"allowRerun\":false}" \
  | jq -r '.reconciliationJobId')"

internal_result="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results?reconciliationJobId=${reconciliation_job}&status=UNMATCHED_INTERNAL" -H "Authorization: Bearer ${analyst_token}" | jq -r '.content[0].id')"
external_result="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results?reconciliationJobId=${reconciliation_job}&status=UNMATCHED_EXTERNAL" -H "Authorization: Bearer ${analyst_token}" | jq -r '.content[0].id')"
internal_detail="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results/${internal_result}" -H "Authorization: Bearer ${analyst_token}")"
external_detail="$(curl --silent --show-error --fail-with-body "${base_url}/api/reconciliation-results/${external_result}" -H "Authorization: Bearer ${analyst_token}")"
internal_transaction="$(jq -r '.internalTransaction.id' <<<"${internal_detail}")"
external_transaction="$(jq -r '.externalTransaction.id' <<<"${external_detail}")"

curl --silent --show-error --fail-with-body -X POST "${base_url}/api/reconciliation-results/${internal_result}/manual-link" \
  -H "Authorization: Bearer ${analyst_token}" -H 'Content-Type: application/json' \
  --data "{\"internalTransactionId\":\"${internal_transaction}\",\"externalTransactionId\":\"${external_transaction}\",\"note\":\"Synthetic demonstration link\",\"expectedVersion\":0}" >/dev/null
curl --silent --show-error --fail-with-body -X POST "${base_url}/api/reconciliation-results/${internal_result}/resolve" \
  -H "Authorization: Bearer ${analyst_token}" -H 'Content-Type: application/json' \
  --data '{"note":"Synthetic demonstration resolved","expectedVersion":0}' >/dev/null

curl --silent --show-error --fail-with-body "${base_url}/api/reports/reconciliation/${reconciliation_job}/summary" \
  -H "Authorization: Bearer ${analyst_token}" | jq .
curl --silent --show-error --fail-with-body "${base_url}/api/reports/reconciliation/${reconciliation_job}/export" \
  -H "Authorization: Bearer ${analyst_token}" -o reconciliation-demo.csv
curl --silent --show-error --fail-with-body "${base_url}/api/audit-events?size=100" \
  -H "Authorization: Bearer ${admin_token}" | jq '.content[] | .eventType'

echo "Demo complete. Report written to reconciliation-demo.csv for job ${reconciliation_job}."
