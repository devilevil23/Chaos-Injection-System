#!/bin/sh
# Register Debezium connectors once Kafka Connect is up.
# Runs inside a tiny curl container (see docker-compose.yml).
set -e

CONNECT_URL="${CONNECT_URL:-http://debezium:8083}"

echo "Waiting for Debezium Connect at $CONNECT_URL ..."
until curl -fsS "$CONNECT_URL/connectors" >/dev/null 2>&1; do
  sleep 3
done
echo "Debezium Connect is up."

register() {
  local name="$1"
  local file="$2"
  if curl -fsS "$CONNECT_URL/connectors/$name" >/dev/null 2>&1; then
    echo "Connector '$name' already registered, skipping."
  else
    echo "Registering connector '$name' from $file ..."
    curl -fsS -X POST -H 'Content-Type: application/json' \
      --data @"$file" "$CONNECT_URL/connectors" | sed 's/^/  /'
    echo
  fi
}

register users-connector /config/users-connector.json
register orders-connector /config/orders-connector.json

echo "All connectors registered. Current status:"
curl -fsS "$CONNECT_URL/connectors?expand=status" || true
