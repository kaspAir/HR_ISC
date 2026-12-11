# Erzeugt eine lokale .env mit zufälligen Passwörtern (wird nicht eingecheckt).
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $root '.env'
if (Test-Path $envFile) { Write-Host '.env existiert bereits - nichts geaendert.'; exit 0 }
function New-Secret { -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 24 | ForEach-Object { [char]$_ }) }
$dev = New-Secret
$lines = @(
  'TP_HTTP_PORT=8480',
  'TP_PUBLIC_URL=http://localhost:8480',
  "POSTGRES_PASSWORD=$(New-Secret)",
  "TP_DB_OWNER_PASSWORD=$(New-Secret)",
  "TP_DB_APP_PASSWORD=$(New-Secret)",
  "KC_DB_PASSWORD=$(New-Secret)",
  "KC_ADMIN_PASSWORD=$(New-Secret)",
  "TP_DEV_USER_PASSWORD=$dev"
)
[System.IO.File]::WriteAllLines($envFile, $lines)
Write-Host ".env erzeugt. Passwort der Entwicklungsbenutzer: $dev"
