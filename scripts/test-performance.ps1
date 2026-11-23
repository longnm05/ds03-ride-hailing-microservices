param(
    [ValidateRange(1, 500)] [int]$Requests = 50,
    [ValidateRange(1, 100)] [int]$Concurrency = 10
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$uri = 'http://localhost:8080/trip/actuator/health'
$client = [System.Net.Http.HttpClient]::new()
$client.Timeout = [TimeSpan]::FromSeconds(15)
$pending = [System.Collections.Generic.List[object]]::new()
$latencies = [System.Collections.Generic.List[double]]::new()
$watch = [System.Diagnostics.Stopwatch]::StartNew()
$started = 0
$failed = 0

try {
    while ($started -lt $Requests -or $pending.Count -gt 0) {
        while ($started -lt $Requests -and $pending.Count -lt $Concurrency) {
            $pending.Add([pscustomobject]@{
                Task = $client.GetAsync($uri)
                StartedAt = $watch.Elapsed.TotalMilliseconds
            })
            $started++
        }
        $tasks = [System.Threading.Tasks.Task[]]@($pending | ForEach-Object Task)
        $index = [System.Threading.Tasks.Task]::WaitAny($tasks)
        $item = $pending[$index]
        $elapsed = $watch.Elapsed.TotalMilliseconds - $item.StartedAt
        try {
            $response = $item.Task.GetAwaiter().GetResult()
            if (-not $response.IsSuccessStatusCode) { $failed++ }
            $response.Dispose()
        } catch { $failed++ }
        $latencies.Add($elapsed)
        $pending.RemoveAt($index)
    }

    $seconds = $watch.Elapsed.TotalSeconds
    $sorted = @($latencies | Sort-Object)
    $p95Index = [math]::Max(0, [math]::Ceiling($sorted.Count * 0.95) - 1)
    $mean = ($latencies | Measure-Object -Average).Average
    Write-Output ("Requests={0}; Concurrency={1}; Failed={2}; Total={3:N2}s; Throughput={4:N1} req/s; Mean={5:N1}ms; P95={6:N1}ms" -f `
        $Requests, $Concurrency, $failed, $seconds, ($Requests / $seconds), $mean, $sorted[$p95Index])
    if ($failed -gt 0) { throw "$failed requests failed" }
} finally {
    $client.Dispose()
}
