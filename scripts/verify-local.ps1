[CmdletBinding()]
param(
    [string]$BaseUrl = "http://127.0.0.1:8081"
)

$ErrorActionPreference = "Stop"
$BaseUrl = $BaseUrl.TrimEnd("/")
$Headers = @{ Accept = "application/json" }
if (-not [string]::IsNullOrWhiteSpace($env:SENTINEL_API_KEY)) {
    $Headers["X-API-Key"] = $env:SENTINEL_API_KEY
}

function Invoke-Sentinel {
    param(
        [Parameter(Mandatory)][ValidateSet("GET", "POST")][string]$Method,
        [Parameter(Mandatory)][string]$Path,
        [object]$Body
    )

    $params = @{
        Uri = "$BaseUrl$Path"
        Method = $Method
        Headers = $Headers
        UseBasicParsing = $true
    }
    if ($null -ne $Body) {
        $params.ContentType = "application/json"
        $params.Body = $Body | ConvertTo-Json -Depth 12 -Compress
    }

    try {
        $response = Invoke-WebRequest @params
        $statusCode = [int]$response.StatusCode
        $content = [string]$response.Content
    }
    catch {
        $webResponse = $_.Exception.Response
        if ($null -eq $webResponse) { throw }
        $statusCode = [int]$webResponse.StatusCode
        if ($webResponse -is [System.Net.Http.HttpResponseMessage]) {
            $content = $webResponse.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        }
        else {
            $reader = [System.IO.StreamReader]::new($webResponse.GetResponseStream())
            try { $content = $reader.ReadToEnd() } finally { $reader.Dispose() }
        }
    }

    $data = $null
    if (-not [string]::IsNullOrWhiteSpace($content)) {
        try { $data = $content | ConvertFrom-Json } catch { throw "Endpoint returned non-JSON content for $Path (HTTP $statusCode)." }
    }
    return [pscustomobject]@{ StatusCode = $statusCode; Data = $data }
}

function Assert-Equal {
    param([object]$Actual, [object]$Expected, [string]$Message)
    if ($Actual -ne $Expected) { throw "$Message Expected '$Expected', received '$Actual'." }
    Write-Host "[PASS] $Message" -ForegroundColor Green
}

Write-Host "SENTINEL AI local end-to-end verification" -ForegroundColor Cyan
Write-Host "Target: $BaseUrl"

# 1. API health contract (also consumed by the React dashboard).
$health = Invoke-Sentinel -Method GET -Path "/api/v1/calls/health"
Assert-Equal $health.StatusCode 200 "API health endpoint returns HTTP 200"
Assert-Equal $health.Data.status "UP" "API health endpoint returns JSON status UP"

# Use unique identifiers so this check never overwrites or collides with existing audit data.
$eventId = "local-e2e-" + [guid]::NewGuid().ToString("N")
$callId = "local-e2e-call-" + [guid]::NewGuid().ToString("N")
$now = [DateTime]::UtcNow.ToString("o")
$event = @{
    eventId = $eventId
    callId = $callId
    occurredAt = $now
    identityVerified = $false
    consentGiven = $false
    messages = @(
        @{
            speaker = "AGENT"
            text = "Your account balance is INR 5000."
            timestamp = $now
        }
    )
}

# 2. First submission must be stored and flagged by deterministic P001.
$first = Invoke-Sentinel -Method POST -Path "/api/v1/calls/evaluate" -Body $event
Assert-Equal $first.StatusCode 201 "First event submission returns HTTP 201"
Assert-Equal $first.Data.status "FLAGGED" "Unverified financial disclosure is flagged"
if (-not (@($first.Data.violations | ForEach-Object { $_.policyId }) -contains "P001")) {
    throw "Expected deterministic policy P001 in the evaluation."
}
Write-Host "[PASS] Finding contains deterministic policy P001" -ForegroundColor Green

# 3. Identical retry must be idempotent and return the original result.
$duplicate = Invoke-Sentinel -Method POST -Path "/api/v1/calls/evaluate" -Body $event
Assert-Equal $duplicate.StatusCode 200 "Identical retry returns HTTP 200"
Assert-Equal $duplicate.Data.duplicate $true "Identical retry is marked duplicate"

# 4. Timeline must contain exactly one persisted event.
$timeline = Invoke-Sentinel -Method GET -Path ("/api/v1/calls/" + [uri]::EscapeDataString($callId) + "/timeline")
Assert-Equal $timeline.StatusCode 200 "Call timeline returns HTTP 200"
$timelineCount = @($timeline.Data).Count
Assert-Equal $timelineCount 1 "Timeline contains one persisted event"

# 5. Replay must return a fresh evaluation without overwriting the first decision.
$replay = Invoke-Sentinel -Method POST -Path ("/api/v1/calls/events/" + [uri]::EscapeDataString($eventId) + "/replay")
Assert-Equal $replay.StatusCode 200 "Replay returns HTTP 200"
Assert-Equal $replay.Data.status "FLAGGED" "Replay re-evaluates the persisted event"

$stored = Invoke-Sentinel -Method GET -Path ("/api/v1/calls/events/" + [uri]::EscapeDataString($eventId))
Assert-Equal $stored.StatusCode 200 "Persisted event can be retrieved"
Assert-Equal $stored.Data.evaluation.evaluatedAt $first.Data.evaluatedAt "Replay leaves the original stored decision unchanged"

Write-Host ""
Write-Host "SUCCESS: all local API, policy, idempotency, persistence, timeline and replay checks passed." -ForegroundColor Green
Write-Host "Synthetic test event: $eventId"
Write-Host "Synthetic test call:  $callId"
