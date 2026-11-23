$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$compose = @('compose', '--env-file', (Join-Path $root '.env'), '-f', (Join-Path $root 'deploy\docker-compose.yml'))
$base = 'http://localhost:8080'
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
$latitude = [math]::Round(18 + (Get-Random -Minimum 0 -Maximum 300000) / 100000, 5)
$longitude = [math]::Round(109 + (Get-Random -Minimum 0 -Maximum 300000) / 100000, 5)
$profile = $null
$trip = $null
$driver = $null

try {
    $driver = Invoke-RestMethod -Method Post -Uri "$base/identity/api/v1/auth/register" -ContentType 'application/json' `
        -Body (@{fullName='Recovery Driver';email="recovery-driver-$suffix@example.test";password='DemoOnly123!';role='DRIVER'} | ConvertTo-Json)
    $passenger = Invoke-RestMethod -Method Post -Uri "$base/identity/api/v1/auth/register" -ContentType 'application/json' `
        -Body (@{fullName='Recovery Passenger';email="recovery-passenger-$suffix@example.test";password='DemoOnly123!';role='PASSENGER'} | ConvertTo-Json)
    $profile = Invoke-RestMethod -Method Post -Uri "$base/driver/api/v1/drivers" `
        -Headers @{Authorization="Bearer $($driver.accessToken)"} -ContentType 'application/json' `
        -Body (@{userId=$driver.userId;displayName=$driver.fullName;vehiclePlate="RC-$suffix";latitude=$latitude;longitude=$longitude} | ConvertTo-Json)
    $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($profile.id)/status" `
        -Headers @{Authorization="Bearer $($driver.accessToken)"} -ContentType 'application/json' -Body '{"status":"AVAILABLE"}'

    & docker @compose stop notification-service | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Cannot stop Notification Service' }

    $trip = Invoke-RestMethod -Method Post -Uri "$base/trip/api/v1/trips" `
        -Headers @{Authorization="Bearer $($passenger.accessToken)";'Idempotency-Key'="recovery-$suffix"} `
        -ContentType 'application/json' `
        -Body (@{passengerId=$passenger.userId;pickupLatitude=$latitude;pickupLongitude=$longitude;destinationLatitude=($latitude+0.01);destinationLongitude=($longitude+0.01)} | ConvertTo-Json)
    for ($i=0; $i -lt 20; $i++) {
        $trip = Invoke-RestMethod -Uri "$base/trip/api/v1/trips/$($trip.id)" -Headers @{Authorization="Bearer $($passenger.accessToken)"}
        if ($trip.status -eq 'DRIVER_ASSIGNED') { break }
        Start-Sleep -Seconds 1
    }
    if ($trip.status -ne 'DRIVER_ASSIGNED' -or $trip.driverId -ne $profile.id) { throw 'Trip was not assigned during Notification Service outage' }

    & docker @compose start notification-service | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Cannot restart Notification Service' }
    $events = @()
    for ($i=0; $i -lt 30; $i++) {
        try { $events = Invoke-RestMethod -Uri "$base/notification/api/v1/notifications/trip/$($trip.id)" -Headers @{Authorization="Bearer $($passenger.accessToken)"} } catch { }
        if (($events | Where-Object eventType -eq 'trip.requested') -and ($events | Where-Object eventType -eq 'trip.driver.assigned')) { break }
        Start-Sleep -Seconds 1
    }
    if (-not (($events | Where-Object eventType -eq 'trip.requested') -and ($events | Where-Object eventType -eq 'trip.driver.assigned'))) {
        throw 'Queued notifications were not recovered after restart'
    }
    Write-Output "PASS: Notification Service stopped; trip events queued and delivered after restart. Trip $($trip.id)"
} finally {
    & docker @compose start notification-service | Out-Null
    if ($trip -and $driver -and $trip.status -eq 'DRIVER_ASSIGNED') {
        try { $null = Invoke-RestMethod -Method Post -Uri "$base/trip/api/v1/trips/$($trip.id)/reject" -Headers @{Authorization="Bearer $($driver.accessToken)"} } catch { }
    }
    if ($profile -and $driver) {
        try { $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($profile.id)/status" -Headers @{Authorization="Bearer $($driver.accessToken)"} -ContentType 'application/json' -Body '{"status":"OFFLINE"}' } catch { }
    }
}
