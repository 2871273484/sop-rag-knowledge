#!/bin/sh
set -eu

ES_URL="${ES_URL:-http://localhost:9200}"
KIBANA_URL="${KIBANA_URL:-http://localhost:5601}"
DATA_VIEW_TITLE="sop-rag-logs-*"
DATA_VIEW_NAME="SOP RAG logs"

echo "Waiting for Elasticsearch..."
i=0
while [ "$i" -lt 40 ]; do
  if curl -fsS "$ES_URL/_cluster/health" >/dev/null 2>&1; then
    break
  fi
  i=$((i + 1))
  sleep 3
done

curl -fsS -X PUT "$ES_URL/_index_template/sop-rag-logs" \
  -H 'Content-Type: application/json' \
  -d '{"index_patterns":["sop-rag-logs-*"],"template":{"settings":{"number_of_shards":1,"number_of_replicas":0}}}' >/dev/null

curl -fsS -X PUT "$ES_URL/sop-rag-logs-*/_settings" \
  -H 'Content-Type: application/json' \
  -d '{"index":{"number_of_replicas":0}}' >/dev/null || true

echo "Waiting for Kibana..."
i=0
while [ "$i" -lt 60 ]; do
  if curl -fsS "$KIBANA_URL/api/status" >/dev/null 2>&1; then
    break
  fi
  i=$((i + 1))
  sleep 3
done

if ! curl -fsS "$KIBANA_URL/api/status" >/dev/null 2>&1; then
  echo "Kibana is not ready: $KIBANA_URL"
  exit 1
fi

existing="$(curl -fsS -H 'kbn-xsrf: true' "$KIBANA_URL/api/data_views" || true)"
if printf '%s' "$existing" | grep -q "$DATA_VIEW_TITLE"; then
  echo "Kibana data view already exists: $DATA_VIEW_TITLE"
  exit 0
fi

response="$(curl -fsS -X POST "$KIBANA_URL/api/data_views/data_view" \
  -H 'kbn-xsrf: true' \
  -H 'Content-Type: application/json' \
  -d "{\"data_view\":{\"title\":\"$DATA_VIEW_TITLE\",\"name\":\"$DATA_VIEW_NAME\",\"timeFieldName\":\"@timestamp\"}}")"

id="$(printf '%s' "$response" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p' | head -n 1)"
if [ -n "$id" ]; then
  curl -fsS -X POST "$KIBANA_URL/api/data_views/default" \
    -H 'kbn-xsrf: true' \
    -H 'Content-Type: application/json' \
    -d "{\"data_view_id\":\"$id\",\"force\":true}" >/dev/null || true
fi

echo "Kibana data view ready: $DATA_VIEW_TITLE"
