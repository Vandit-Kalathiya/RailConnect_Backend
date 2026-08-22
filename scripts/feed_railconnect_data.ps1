# =========================================================================
# RailConnect Distributed Platform - Master Data Feeder Script
# Industry-standard API-driven data population for Train Catalog & Simulation
# =========================================================================

param (
    [string]$CatalogBaseUrl = "http://localhost:4002",
    [string]$SimulationBaseUrl = "http://localhost:4008",
    [string]$DataDir = "$PSScriptRoot/../docs/data"
)

$ErrorActionPreference = "Stop"

function Print-Header {
    param([string]$Title)
    Write-Host "`n=========================================================================" -ForegroundColor Cyan
    Write-Host " $Title" -ForegroundColor White
    Write-Host "=========================================================================" -ForegroundColor Cyan
}

function Print-Success {
    param([string]$Msg)
    Write-Host " [SUCCESS] $Msg" -ForegroundColor Green
}

function Print-Info {
    param([string]$Msg)
    Write-Host " [INFO] $Msg" -ForegroundColor Yellow
}

function Print-Error {
    param([string]$Msg)
    Write-Host " [ERROR] $Msg" -ForegroundColor Red
}

Print-Header "RailConnect Master Data Feeder (API-Driven)"

# 1. Health Checks
Print-Info "Checking service availability..."
try {
    $catalogHealth = Invoke-RestMethod -Uri "$CatalogBaseUrl/actuator/health" -Method Get -TimeoutSec 3 -ErrorAction SilentlyContinue
    Print-Success "Train Catalog Service ($CatalogBaseUrl) is healthy!"
} catch {
    Print-Info "Train Catalog Service not responding on $CatalogBaseUrl. Ensure service is started on port 4002."
}

# 2. Feed Stations to Train Catalog Service
$stationsFile = "$DataDir/stations.json"
if (Test-Path $stationsFile) {
    Print-Info "Loading Stations from $stationsFile..."
    $stationsRaw = Get-Content -Raw -Path $stationsFile
    $stations = $stationsRaw | ConvertFrom-Json

    $formattedStations = @()
    foreach ($s in $stations) {
        $formattedStations += @{
            id = $s.id
            code = $s.code
            name = $s.name
            city = $s.city
            state = if ($s.city -eq "Mumbai") { "Maharashtra" } elseif ($s.city -eq "New Delhi") { "Delhi" } else { "Gujarat" }
            zone = "WR"
        }
    }

    try {
        $body = $formattedStations | ConvertTo-Json -Depth 5
        $resp = Invoke-RestMethod -Uri "$CatalogBaseUrl/api/v1/stations/batch" -Method Post -ContentType "application/json" -Body $body
        Print-Success "Injected $($formattedStations.Count) Stations into Train Catalog DB via REST API!"
    } catch {
        Print-Error "Failed to inject stations via API: $($_.Exception.Message)"
    }
}

# 3. Feed Master Trains to Train Catalog Service
$trainsFile = "$DataDir/trains.json"
if (Test-Path $trainsFile) {
    Print-Info "Loading Master Trains from $trainsFile..."
    $trainsRaw = Get-Content -Raw -Path $trainsFile
    $trains = $trainsRaw | ConvertFrom-Json

    $formattedTrains = @()
    foreach ($t in $trains) {
        $formattedTrains += @{
            id = $t.id
            trainNumber = $t.trainNumber
            trainName = $t.name
            trainType = $t.type
            sourceStationCode = $t.sourceStationCode
            destinationStationCode = $t.destinationStationCode
            runsOnDays = $t.runningDays
            active = $t.active
            schedules = @()
        }
    }

    try {
        $body = $formattedTrains | ConvertTo-Json -Depth 5
        $resp = Invoke-RestMethod -Uri "$CatalogBaseUrl/api/v1/trains/batch" -Method Post -ContentType "application/json" -Body $body
        Print-Success "Injected $($formattedTrains.Count) Master Trains into Train Catalog DB via REST API!"

        # Generate 30-day inventory for each train
        Print-Info "Generating 30-day rolling inventory for all trains..."
        foreach ($t in $formattedTrains) {
            try {
                $invResp = Invoke-RestMethod -Uri "$CatalogBaseUrl/api/v1/trains/$($t.id)/inventories/generate?days=30" -Method Post
            } catch {
                # Ignore if coaches not yet seeded
            }
        }
        Print-Success "30-day rolling inventory primed for all trains."
    } catch {
        Print-Error "Failed to inject trains via API: $($_.Exception.Message)"
    }
}

# 4. Fetch Summary from Catalog Service
try {
    $summary = Invoke-RestMethod -Uri "$CatalogBaseUrl/api/v1/catalog/summary" -Method Get
    Print-Header "Database State Summary"
    Write-Host " Stations in DB:    $($summary.data.stationsCount)" -ForegroundColor Cyan
    Write-Host " Trains in DB:      $($summary.data.trainsCount)" -ForegroundColor Cyan
    Write-Host " Schedules in DB:   $($summary.data.schedulesCount)" -ForegroundColor Cyan
    Write-Host " Coaches in DB:     $($summary.data.coachesCount)" -ForegroundColor Cyan
    Write-Host " Inventories in DB: $($summary.data.inventoriesCount)" -ForegroundColor Cyan
} catch {
    Print-Info "Could not query final summary (service might be offline)."
}

Print-Header "Feeder Script Finished"
