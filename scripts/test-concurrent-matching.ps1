$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$base = 'http://localhost:8080'
$line = Get-Content (Join-Path (Split-Path $PSScriptRoot -Parent) '.env') | Where-Object { $_ -match '^INTERNAL_SERVICE_KEY=' } | Select-Object -First 1
if (-not $line) { throw 'Thiếu INTERNAL_SERVICE_KEY trong .env' }
$internal = @{ 'X-Internal-Service-Key' = $line.Substring('INTERNAL_SERVICE_KEY='.Length) }
$oldAvailable = Invoke-RestMethod "$base/driver/api/v1/drivers/available" -Headers $internal
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
$pickupLatitude = [math]::Round(18 + (Get-Random -Minimum 0 -Maximum 300000) / 100000, 5)
$pickupLongitude = [math]::Round(109 + (Get-Random -Minimum 0 -Maximum 300000) / 100000, 5)
$profile = $null
$assignedTripId = $null

try {
    foreach ($old in $oldAvailable) {
        $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($old.id)/status" -Headers $internal `
            -ContentType 'application/json' -Body '{"status":"OFFLINE"}'
    }
    $driver = Invoke-RestMethod -Method Post -Uri "$base/identity/api/v1/auth/register" -ContentType 'application/json' `
        -Body (@{fullName='Concurrent Driver';email="concurrent-driver-$suffix@example.test";password='DemoOnly123!';role='DRIVER'} | ConvertTo-Json)
    $passengers = @(1,2 | ForEach-Object {
        Invoke-RestMethod -Method Post -Uri "$base/identity/api/v1/auth/register" -ContentType 'application/json' `
            -Body (@{fullName="Concurrent Passenger $_";email="concurrent-passenger-$_-$suffix@example.test";password='DemoOnly123!';role='PASSENGER'} | ConvertTo-Json)
    })
    $profile = Invoke-RestMethod -Method Post -Uri "$base/driver/api/v1/drivers" `
        -Headers @{Authorization="Bearer $($driver.accessToken)"} -ContentType 'application/json' `
        -Body (@{userId=$driver.userId;displayName=$driver.fullName;vehiclePlate="CC-$suffix";latitude=$pickupLatitude;longitude=$pickupLongitude} | ConvertTo-Json)
    $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($profile.id)/status" `
        -Headers @{Authorization="Bearer $($driver.accessToken)"} -ContentType 'application/json' -Body '{"status":"AVAILABLE"}'

    $client = [System.Net.Http.HttpClient]::new()
    $tasks = @()
    foreach ($index in 0,1) {
        $request = [System.Net.Http.HttpRequestMessage]::new([System.Net.Http.HttpMethod]::Post, "$base/trip/api/v1/trips")
        $request.Headers.Add('Authorization', "Bearer $($passengers[$index].accessToken)")
        $request.Headers.Add('Idempotency-Key', "concurrent-$suffix-$index")
        $body = @{passengerId=$passengers[$index].userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude+0.01);destinationLongitude=($pickupLongitude+0.01)} | ConvertTo-Json
        $request.Content = [System.Net.Http.StringContent]::new($body, [System.Text.Encoding]::UTF8, 'application/json')
        $tasks += $client.SendAsync($request)
    }
    [System.Threading.Tasks.Task]::WaitAll($tasks)
    $trips = @()
    foreach ($task in $tasks) {
        $response = $task.Result
        if ([int]$response.StatusCode -ne 201) { throw "Concurrent create returned $($response.StatusCode)" }
        $trips += ($response.Content.ReadAsStringAsync().Result | ConvertFrom-Json)
    }
    $client.Dispose()

    for ($attempt=0; $attempt -lt 20; $attempt++) {
        for ($index=0; $index -lt 2; $index++) {
            $trips[$index] = Invoke-RestMethod "$base/trip/api/v1/trips/$($trips[$index].id)" `
                -Headers @{Authorization="Bearer $($passengers[$index].accessToken)"}
        }
        if (-not ($trips | Where-Object status -eq 'REQUESTED')) { break }
        Start-Sleep -Seconds 1
    }
    $assigned = @($trips | Where-Object status -eq 'DRIVER_ASSIGNED')
    $cancelled = @($trips | Where-Object { $_.status -eq 'CANCELLED' -and $_.cancellationReason -eq 'NO_DRIVER' })
    if ($assigned.Count -ne 1 -or $cancelled.Count -ne 1 -or $assigned[0].driverId -ne $profile.id) {
        throw "Invalid concurrent result: $(($trips | ForEach-Object { "$($_.status)/$($_.driverId)/$($_.cancellationReason)" }) -join ', ')"
    }
    $assignedTripId = $assigned[0].id
    Write-Output "PASS: two concurrent passengers; one driver assigned once, other trip cancelled with NO_DRIVER."
} finally {
    if ($profile) {
        if ($assignedTripId -and $driver) {
            try { $null = Invoke-RestMethod -Method Post -Uri "$base/trip/api/v1/trips/$assignedTripId/reject" -Headers @{Authorization="Bearer $($driver.accessToken)"} } catch { }
        }
        try { $null = Invoke-RestMethod -Method Post -Uri "$base/driver/api/v1/drivers/$($profile.id)/release" -Headers $internal } catch { }
        try { $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($profile.id)/status" -Headers $internal -ContentType 'application/json' -Body '{"status":"OFFLINE"}' } catch { }
    }
    foreach ($old in $oldAvailable) {
        try { $null = Invoke-RestMethod -Method Put -Uri "$base/driver/api/v1/drivers/$($old.id)/status" -Headers $internal -ContentType 'application/json' -Body '{"status":"AVAILABLE"}' }
        catch { Write-Warning "Không khôi phục được tài xế $($old.id)" }
    }
}
