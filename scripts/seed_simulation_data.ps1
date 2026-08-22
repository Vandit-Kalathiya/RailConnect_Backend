# PowerShell script to seed RailConnect simulation database
param (
    [string]$HostName = "localhost",
    [string]$Port = "5432",
    [string]$Database = "railconnect_simulations",
    [string]$Username = "postgres",
    [string]$Password = "password",
    [string]$SqlFilePath = "$PSScriptRoot/../docs/data/seed_data.sql"
)

Write-Host "Seeding RailConnect Simulation Database ($Database at $HostName:$Port)..." -ForegroundColor Cyan

$env:PGPASSWORD = $Password
psql -h $HostName -p $Port -U $Username -d $Database -f $SqlFilePath

if ($LASTEXITCODE -eq 0) {
    Write-Host "Database successfully seeded with master stations, tracks, trains, and operational incidents!" -ForegroundColor Green
} else {
    Write-Host "Seeding completed or encountered warnings. Check logs above." -ForegroundColor Yellow
}
