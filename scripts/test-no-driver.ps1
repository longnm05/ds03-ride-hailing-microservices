$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$base = 'http://localhost:8080'
$line = Get-Content (Join-Path $root '.env') | Where-Object { $_ -match '^INTERNAL_SERVICE_KEY=' } | Select-Object -First 1
if (-not $line) { throw 'Thiếu INTERNAL_SERVICE_KEY trong .env' }
$internalKey = $line.Substring('INTERNAL_SERVICE_KEY='.Length)
$headers = @{ 'X-Internal-Service-Key' = $internalKey }
$available = Invoke-RestMethod -Uri "$base/driver/api/v1/drivers/available" -Headers $headers

try {
    foreach ($profile in $available) {
        $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($profile.id)/status" `
            -Headers $headers -ContentType 'application/json' -Body '{"status":"OFFLINE"}'
    }

    $suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
    $passenger = Invoke-RestMethod -Method Post -Uri "$base/identity/api/v1/auth/register" `
        -ContentType 'application/json' -Body (@{fullName='No Driver Passenger';email="no-driver-$suffix@example.test";password='DemoOnly123!';role='PASSENGER'} | ConvertTo-Json)
    $trip = Invoke-RestMethod -Method Post -Uri "$base/trip/api/v1/trips" `
        -Headers @{Authorization="Bearer $($passenger.accessToken)";'Idempotency-Key'="no-driver-$suffix"} `
        -ContentType 'application/json' -Body (@{passengerId=$passenger.userId;pickupLatitude=10.7769;pickupLongitude=106.7009;destinationLatitude=10.8;destinationLongitude=106.7} | ConvertTo-Json)

    for ($i=0; $i -lt 20; $i++) {
        $trip = Invoke-RestMethod -Uri "$base/trip/api/v1/trips/$($trip.id)" -Headers @{Authorization="Bearer $($passenger.accessToken)"}
        if ($trip.status -eq 'CANCELLED') { break }
        Start-Sleep -Seconds 1
    }
    if ($trip.status -ne 'CANCELLED' -or $trip.cancellationReason -ne 'NO_DRIVER') {
        throw "Expected NO_DRIVER cancellation, got $($trip.status)/$($trip.cancellationReason)"
    }
    Write-Output "PASS: no available driver -> CANCELLED/NO_DRIVER. Trip $($trip.id)"
} finally {
    foreach ($profile in $available) {
        try {
            $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($profile.id)/status" `
                -Headers $headers -ContentType 'application/json' -Body '{"status":"AVAILABLE"}'
        } catch { Write-Warning "Không khôi phục được trạng thái tài xế $($profile.id): $($_.Exception.Message)" }
    }
}
