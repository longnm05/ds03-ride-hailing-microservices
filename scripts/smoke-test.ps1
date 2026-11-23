$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080'
$suffix = [guid]::NewGuid().ToString('N').Substring(0, 12)
$password = 'DemoOnly123!'
$pickupLatitude = [math]::Round(18 + (Get-Random -Minimum 0 -Maximum 300000) / 100000, 5)
$pickupLongitude = [math]::Round(109 + (Get-Random -Minimum 0 -Maximum 300000) / 100000, 5)

function Api($method, $path, $body, $token, $extraHeaders = @{}) {
    $headers = @{}
    foreach ($key in $extraHeaders.Keys) { $headers[$key] = $extraHeaders[$key] }
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $args = @{ Method = $method; Uri = "$base$path"; Headers = $headers; ContentType = 'application/json' }
    if ($null -ne $body) { $args.Body = $body | ConvertTo-Json -Depth 10 }
    Invoke-RestMethod @args
}

function ExpectStatus($expected, $method, $path, $body, $token, $headers = @{}) {
    try {
        $null = Api $method $path $body $token $headers
        throw "Expected HTTP ${expected}: $method $path was allowed"
    } catch {
        $code = [int]$_.Exception.Response.StatusCode
        if ($code -ne $expected) { throw }
    }
}

function ExpectForbidden($method, $path, $body, $token, $headers = @{}) {
    ExpectStatus 403 $method $path $body $token $headers
}

function WaitAssigned($tripId, $token) {
    for ($attempt=0; $attempt -lt 20; $attempt++) {
        $current = Api GET "/trip/api/v1/trips/$tripId" $null $token
        if ($current.status -eq 'DRIVER_ASSIGNED') { return $current }
        Start-Sleep -Seconds 1
    }
    throw "Trip $tripId was not assigned"
}

$passenger = Api POST '/identity/api/v1/auth/register' @{fullName='Test Passenger';email="passenger-$suffix@example.test";password=$password;role='PASSENGER'} $null
$driver = Api POST '/identity/api/v1/auth/register' @{fullName='Test Driver';email="driver-$suffix@example.test";password=$password;role='DRIVER'} $null
$other = Api POST '/identity/api/v1/auth/register' @{fullName='Other Passenger';email="other-$suffix@example.test";password=$password;role='PASSENGER'} $null

ExpectStatus 400 POST '/trip/api/v1/trips' @{passengerId=$passenger.userId;pickupLatitude=91;pickupLongitude=$pickupLongitude;destinationLatitude=10.8;destinationLongitude=106.7} $passenger.accessToken @{'Idempotency-Key'="invalid-$suffix"}
ExpectForbidden POST '/driver/api/v1/drivers' @{userId=$passenger.userId;vehiclePlate="TEST-$suffix";latitude=$pickupLatitude;longitude=$pickupLongitude} $passenger.accessToken
ExpectForbidden POST '/driver/api/v1/drivers' @{userId=$passenger.userId;vehiclePlate="TEST-$suffix";latitude=$pickupLatitude;longitude=$pickupLongitude} $driver.accessToken
ExpectForbidden POST '/payment/api/v1/payments/charge' @{tripId=[guid]::NewGuid();amount=12000;simulateFailure=$false} $null
$profile = Api POST '/driver/api/v1/drivers' @{userId=$driver.userId;displayName=$driver.fullName;vehiclePlate="TEST-$suffix";latitude=$pickupLatitude;longitude=$pickupLongitude} $driver.accessToken
$null = Api PUT "/driver/api/v1/drivers/$($profile.id)/status" @{status='AVAILABLE'} $driver.accessToken
ExpectForbidden PUT "/driver/api/v1/drivers/$($profile.id)/status" @{status='OFFLINE'} $passenger.accessToken

$trip = Api POST '/trip/api/v1/trips' @{passengerId=$passenger.userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude + 0.012);destinationLongitude=($pickupLongitude + 0.012);paymentMethod='PAY_LATER'} $passenger.accessToken @{'Idempotency-Key'="smoke-$suffix"}
ExpectForbidden GET "/trip/api/v1/trips/$($trip.id)" $null $other.accessToken
ExpectForbidden POST '/trip/api/v1/trips' @{passengerId=$passenger.userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude + 0.012);destinationLongitude=($pickupLongitude + 0.012)} $other.accessToken @{'Idempotency-Key'="other-$suffix"}
ExpectStatus 409 POST '/trip/api/v1/trips' @{passengerId=$other.userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude + 0.012);destinationLongitude=($pickupLongitude + 0.012)} $other.accessToken @{'Idempotency-Key'="smoke-$suffix"}

for ($i=0; $i -lt 30; $i++) {
    $trip = Api GET "/trip/api/v1/trips/$($trip.id)" $null $passenger.accessToken
    if ($trip.status -eq 'DRIVER_ASSIGNED') { break }
    Start-Sleep -Seconds 1
}
if ($trip.status -ne 'DRIVER_ASSIGNED') { throw "Trip not assigned: $($trip.status)" }
if ($trip.driverId -ne $profile.id) { throw "Wrong driver assigned: $($trip.driverId)" }
ExpectStatus 409 PUT "/driver/api/v1/drivers/$($profile.id)/status" @{status='AVAILABLE'} $driver.accessToken

$active = Api GET "/trip/api/v1/trips/driver/$($profile.id)/active" $null $driver.accessToken
if (-not ($active | Where-Object id -eq $trip.id)) { throw 'Assigned trip missing from driver list' }
$trip = Api POST "/trip/api/v1/trips/$($trip.id)/accept" $null $driver.accessToken
if ($trip.status -ne 'DRIVER_ACCEPTED') { throw "Accept failed: $($trip.status)" }
$trip = Api POST "/trip/api/v1/trips/$($trip.id)/complete" $null $driver.accessToken
if ($trip.status -ne 'COMPLETED') { throw "Complete failed: $($trip.status)" }
ExpectForbidden GET "/notification/api/v1/notifications/trip/$($trip.id)" $null $other.accessToken
$events = @()
for ($i=0; $i -lt 10; $i++) {
    $events = Api GET "/notification/api/v1/notifications/trip/$($trip.id)" $null $passenger.accessToken
    if ($events | Where-Object eventType -eq 'trip.completed') { break }
    Start-Sleep -Seconds 1
}
if (-not ($events | Where-Object eventType -eq 'trip.completed')) { throw "Passenger did not receive trip.completed notification for $($trip.id); returned: $(($events | ForEach-Object eventType) -join ',')" }
$profile = Api GET "/driver/api/v1/drivers/user/$($driver.userId)" $null $driver.accessToken
if ($profile.status -ne 'AVAILABLE') { throw "Driver not released: $($profile.status)" }

$failedTrip = Api POST '/trip/api/v1/trips' @{passengerId=$passenger.userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude + 0.012);destinationLongitude=($pickupLongitude + 0.012);paymentMethod='PAY_LATER'} $passenger.accessToken @{'Idempotency-Key'="payment-failure-$suffix"}
$failedTrip = WaitAssigned $failedTrip.id $passenger.accessToken
if ($failedTrip.driverId -ne $profile.id) { throw 'Wrong driver for simulated payment failure' }
$null = Api POST "/trip/api/v1/trips/$($failedTrip.id)/accept" $null $driver.accessToken
$failedTrip = Api POST "/trip/api/v1/trips/$($failedTrip.id)/complete?simulatePaymentFailure=true" $null $driver.accessToken
if ($failedTrip.status -ne 'CANCELLED' -or $failedTrip.cancellationReason -ne 'PAYMENT_FAILED') { throw 'Payment compensation failed' }
$profile = Api GET "/driver/api/v1/drivers/user/$($driver.userId)" $null $driver.accessToken
if ($profile.status -ne 'AVAILABLE') { throw 'Driver not released after payment failure' }

$rejectedTrip = Api POST '/trip/api/v1/trips' @{passengerId=$passenger.userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude + 0.012);destinationLongitude=($pickupLongitude + 0.012);paymentMethod='PAY_LATER'} $passenger.accessToken @{'Idempotency-Key'="driver-reject-$suffix"}
$rejectedTrip = WaitAssigned $rejectedTrip.id $passenger.accessToken
if ($rejectedTrip.driverId -ne $profile.id) { throw 'Wrong driver for reject test' }
$rejectedTrip = Api POST "/trip/api/v1/trips/$($rejectedTrip.id)/reject" $null $driver.accessToken
if ($rejectedTrip.status -ne 'CANCELLED' -or $rejectedTrip.cancellationReason -ne 'DRIVER_REJECTED') { throw 'Driver reject flow failed' }
$profile = Api GET "/driver/api/v1/drivers/user/$($driver.userId)" $null $driver.accessToken
if ($profile.status -ne 'AVAILABLE') { throw 'Driver not released after reject' }

$prepaidTrip = Api POST '/trip/api/v1/trips' @{passengerId=$passenger.userId;pickupLatitude=$pickupLatitude;pickupLongitude=$pickupLongitude;destinationLatitude=($pickupLatitude + 0.012);destinationLongitude=($pickupLongitude + 0.012);paymentMethod='PAY_NOW'} $passenger.accessToken @{'Idempotency-Key'="prepaid-$suffix"}
$prepaidTrip = WaitAssigned $prepaidTrip.id $passenger.accessToken
$null = Api POST "/trip/api/v1/trips/$($prepaidTrip.id)/accept" $null $driver.accessToken
$prepaidTrip = Api POST "/trip/api/v1/trips/$($prepaidTrip.id)/complete" $null $driver.accessToken
if ($prepaidTrip.status -ne 'COMPLETED' -or $prepaidTrip.paymentMethod -ne 'PAY_NOW') { throw 'Prepaid trip flow failed' }
$profile = Api GET "/driver/api/v1/drivers/user/$($driver.userId)" $null $driver.accessToken
if ($profile.status -ne 'AVAILABLE') { throw 'Driver not released after prepaid trip' }

$null = Api PUT "/driver/api/v1/drivers/$($profile.id)/status" @{status='OFFLINE'} $driver.accessToken
Write-Output "PASS: roles, matching, pay-later, prepayment, notifications, compensation, driver reject. Trips $($trip.id), $($failedTrip.id), $($rejectedTrip.id), $($prepaidTrip.id)"
