#!/usr/bin/env bash
# Chaos Engineering Demo Script
# Run this after starting the app: ./mvnw spring-boot:run
BASE="http://localhost:8080"

echo "=== Chaos Engineering Demo ==="
echo ""

echo "1. Check current chaos status"
curl -s "$BASE/chaos/status" | python3 -m json.tool
echo ""

echo "2. Hit payment service (should succeed)"
curl -s "$BASE/payment/process?orderId=ORD-001&amount=49.99" | python3 -m json.tool
echo ""

echo "3. Inject 70% failure rate into payment service"
curl -s -X POST "$BASE/payment/configure?failureRate=70" | python3 -m json.tool
echo ""

echo "4. Hit payment 10 times — watch circuit breaker trip..."
for i in $(seq 1 10); do
  echo -n "  Call $i: "
  curl -s "$BASE/payment/process?orderId=ORD-00$i&amount=9.99" | python3 -m json.tool | grep '"status"'
done
echo ""

echo "5. Check circuit breaker state"
curl -s "$BASE/circuit-breakers/status" | python3 -m json.tool
echo ""

echo "6. Enable global latency injection (1500ms)"
curl -s -X POST "$BASE/chaos/latency?enabled=true&ms=1500" | python3 -m json.tool
echo ""

echo "7. Hit inventory (will be slow)"
time curl -s "$BASE/inventory/check?productId=SKU-999" | python3 -m json.tool
echo ""

echo "8. Reset all chaos"
curl -s -X POST "$BASE/chaos/reset" | python3 -m json.tool
curl -s -X POST "$BASE/payment/configure?failureRate=0" | python3 -m json.tool
echo ""

echo "=== Demo complete. Metrics at http://localhost:8080/actuator/prometheus ==="
echo "=== Grafana dashboard at http://localhost:3000 (admin/admin) ==="
