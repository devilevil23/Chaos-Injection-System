# Smoke test for the event-driven chaos-engineering stack.
# Hits services directly (not via gateway) to avoid the localhost-routes issue.
$ErrorActionPreference = 'Continue'
$ProgressPreference    = 'SilentlyContinue'

function Hit($method, $url, $body) {
    try {
        if ($body) {
            $r = Invoke-RestMethod -Method $method -Uri $url -ContentType 'application/json' -Body $body -TimeoutSec 10
        } else {
            $r = Invoke-RestMethod -Method $method -Uri $url -TimeoutSec 10
        }
        return $r
    } catch {
        Write-Host "  ERROR on $method $url : $($_.Exception.Message)" -ForegroundColor Red
        return $null
    }
}

$stamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$email = "alice.smoke.$stamp@example.com"
Write-Host "`n========== 1. Create a user ($email) ==========" -ForegroundColor Cyan
$userBody = "{""name"":""Alice Smoke $stamp"",""email"":""$email""}"
$u = Hit POST 'http://localhost:8081/api/users' $userBody
$u | ConvertTo-Json -Compress | Write-Host
$userId = $u.id
if (-not $userId) { Write-Host "Aborting: no user id" -ForegroundColor Red; exit 1 }

Write-Host "`n========== 2. Create an order for userId=$userId ==========" -ForegroundColor Cyan
$orderBody = "{""userId"":$userId,""product"":""Smoke Widget"",""quantity"":2,""price"":19.99}"
$o = Hit POST 'http://localhost:8082/api/orders' $orderBody
$o | ConvertTo-Json -Compress | Write-Host

Write-Host "`n========== 3. Inject chaos rule (latency on user-service) ==========" -ForegroundColor Cyan
$ruleBody = '{"service":"user-service","type":"latency","enabled":true,"latencyMs":300,"failureRate":0,"ttlSeconds":60}'
$rule = Hit POST 'http://localhost:8083/chaos/inject' $ruleBody
$rule | ConvertTo-Json -Compress | Write-Host

Write-Host "`n========== 4. Current chaos rules (from Redis via chaos-service) ==========" -ForegroundColor Cyan
Hit GET 'http://localhost:8083/chaos/rules' $null | ConvertTo-Json -Compress | Write-Host

Write-Host "`n========== 5. Wait 5s for Kafka + CDC to propagate ==========" -ForegroundColor Cyan
Start-Sleep -Seconds 5

Write-Host "`n========== 6. CDC stats ==========" -ForegroundColor Cyan
Hit GET 'http://localhost:8083/chaos/cdc/stats' $null | ConvertTo-Json -Compress | Write-Host

Write-Host "`n========== 7. Kafka topics ==========" -ForegroundColor Cyan
docker exec chaos-kafka /usr/bin/kafka-topics --bootstrap-server kafka:9092 --list 2>&1 | Sort-Object

Write-Host "`n========== 8. Messages on orders.events ==========" -ForegroundColor Cyan
docker exec chaos-kafka /usr/bin/kafka-console-consumer --bootstrap-server kafka:9092 --topic orders.events --from-beginning --timeout-ms 4000 --max-messages 5 2>&1

Write-Host "`n========== 9. Messages on cdc.public.orders ==========" -ForegroundColor Cyan
docker exec chaos-kafka /usr/bin/kafka-console-consumer --bootstrap-server kafka:9092 --topic cdc.public.orders --from-beginning --timeout-ms 4000 --max-messages 5 2>&1

Write-Host "`n========== 10. Messages on cdc.public.users ==========" -ForegroundColor Cyan
docker exec chaos-kafka /usr/bin/kafka-console-consumer --bootstrap-server kafka:9092 --topic cdc.public.users --from-beginning --timeout-ms 4000 --max-messages 5 2>&1

Write-Host "`n========== 11. Messages on chaos.events ==========" -ForegroundColor Cyan
docker exec chaos-kafka /usr/bin/kafka-console-consumer --bootstrap-server kafka:9092 --topic chaos.events --from-beginning --timeout-ms 4000 --max-messages 5 2>&1

Write-Host "`n========== 12. Chaos audit log ==========" -ForegroundColor Cyan
Hit GET 'http://localhost:8083/chaos/audit' $null | ConvertTo-Json -Compress -Depth 5 | Write-Host

Write-Host "`n========== 13. Redis: chaos rule keys ==========" -ForegroundColor Cyan
docker exec chaos-redis redis-cli KEYS 'chaos:*'

Write-Host "`n========== 14. Zipkin services ==========" -ForegroundColor Cyan
Hit GET 'http://localhost:9411/api/v2/services' $null | ConvertTo-Json -Compress | Write-Host

Write-Host "`n========== SMOKE TEST COMPLETE ==========" -ForegroundColor Green
