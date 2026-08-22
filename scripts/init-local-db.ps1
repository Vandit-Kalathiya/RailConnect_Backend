# =========================================================================
# RailConnect Local PostgreSQL Auto-Initializer Script
# =========================================================================
param(
    [string]$HostName = "localhost",
    [int]$Port = 5432,
    [string]$User = "postgres",
    [string]$Password = "2512"
)

# 1. Try reading from .env if present
$envFile = Join-Path $PSScriptRoot "..\.env"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $parts = $line.Split('=', 2)
            if ($parts.Length -eq 2) {
                $k = $parts[0].Trim()
                $v = $parts[1].Trim()
                if ($k -eq "DB_USERNAME" -or $k -eq "POSTGRES_USER") { $User = $v }
                if ($k -eq "DB_PASSWORD" -or $k -eq "POSTGRES_PASSWORD") { $Password = $v }
                if ($k -eq "POSTGRES_PORT") { $Port = [int]$v }
            }
        }
    }
}

# 2. Locate PostgreSQL 18 psql.exe
$psqlPath = "C:\Program Files\PostgreSQL\18\bin\psql.exe"
if (-not (Test-Path $psqlPath)) {
    if (Get-Command psql -ErrorAction SilentlyContinue) {
        $psqlPath = "psql"
    } else {
        Write-Error "PostgreSQL 18 psql.exe not found at 'C:\Program Files\PostgreSQL\18\bin\psql.exe'."
        exit 1
    }
}

if (-not $psqlPath) {
    Write-Error "psql.exe not found in PATH or standard PostgreSQL installation folders."
    exit 1
}

Write-Host "==> Connecting to PostgreSQL on ${HostName}:${Port} as ${User}..." -ForegroundColor Cyan
$env:PGPASSWORD = $Password

$databases = @(
    "railconnect_users",
    "railconnect_train_catalogs",
    "railconnect_bookings",
    "railconnect_payments",
    "railconnect_notifications",
    "railconnect_feedbacks",
    "railconnect_insights",
    "railconnect_simulations"
)

foreach ($db in $databases) {
    $checkSql = "SELECT 1 FROM pg_database WHERE datname = '$db';"
    $exists = & $psqlPath -h $HostName -p $Port -U $User -d postgres -t -A -c $checkSql 2>$null

    if ($exists -eq "1") {
        Write-Host "  [OK] Database '$db' already exists." -ForegroundColor Green
    } else {
        Write-Host "  [+] Creating database '$db'..." -ForegroundColor Yellow
        & $psqlPath -h $HostName -p $Port -U $User -d postgres -c "CREATE DATABASE $db;" 2>$null
        & $psqlPath -h $HostName -p $Port -U $User -d postgres -c "GRANT ALL PRIVILEGES ON DATABASE $db TO $User;" 2>$null
        Write-Host "  [OK] Database '$db' created successfully." -ForegroundColor Green
    }
}

Write-Host "==> All RailConnect databases are initialized and ready!" -ForegroundColor Cyan
