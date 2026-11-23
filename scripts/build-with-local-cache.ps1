param(
    [ValidateSet('identity-service', 'driver-service', 'trip-service', 'matching-service', 'payment-service', 'notification-service')]
    [string[]]$Services = @('driver-service', 'trip-service', 'matching-service', 'payment-service', 'notification-service')
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$repository = Join-Path $env:USERPROFILE '.m2\repository'
if (-not (Test-Path -LiteralPath $repository)) {
    throw "Không tìm thấy Maven cache tại $repository. Hãy dùng docker compose build khi có mạng."
}

$metadata = Join-Path $repository 'org\apache\maven\plugins\maven-surefire-plugin\3.5.3\_remote.repositories'
$mirrorId = 'central'
if (Test-Path -LiteralPath $metadata) {
    foreach ($line in Get-Content -LiteralPath $metadata) {
        if ($line -match '\.pom>(central-[^=]+)=') { $mirrorId = $Matches[1]; break }
    }
}

$settings = Join-Path $root 'deploy\.maven-local-settings.xml'
$xml = @"
<settings xmlns="http://maven.apache.org/SETTINGS/1.2.0">
  <mirrors><mirror><id>$mirrorId</id><mirrorOf>*</mirrorOf><url>https://repo.maven.apache.org/maven2</url></mirror></mirrors>
</settings>
"@
[System.IO.File]::WriteAllText($settings, $xml, [System.Text.UTF8Encoding]::new($false))

try {
    foreach ($service in $Services) {
        $source = Join-Path $root "src\$service"
        $jar = "$service-0.0.1-SNAPSHOT.jar"
        Write-Output "Building $service using existing Maven cache..."
        & docker run --rm `
            --mount "type=bind,source=$source,target=/workspace" `
            --mount "type=bind,source=$repository,target=/root/.m2/repository,readonly" `
            --mount "type=bind,source=$settings,target=/tmp/offline-settings.xml,readonly" `
            -w /workspace maven:3.9-eclipse-temurin-21 `
            mvn -o -s /tmp/offline-settings.xml -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw "Maven build failed: $service" }

        & docker build -f (Join-Path $root 'deploy\Dockerfile.local-jar') `
            --build-arg "JAR_FILE=$jar" -t "deploy-$service" (Join-Path $source 'target')
        if ($LASTEXITCODE -ne 0) { throw "Docker build failed: $service" }
    }

    & docker compose --env-file (Join-Path $root '.env') `
        -f (Join-Path $root 'deploy\docker-compose.yml') `
        up -d --no-deps --force-recreate @Services web-ui
    if ($LASTEXITCODE -ne 0) { throw 'Docker Compose failed' }
} finally {
    Remove-Item -LiteralPath $settings -ErrorAction SilentlyContinue
}
