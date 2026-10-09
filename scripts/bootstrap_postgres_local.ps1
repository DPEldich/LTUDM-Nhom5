param([string]$AdminUser = 'postgres')
$ErrorActionPreference = 'Stop'
$psqlCommand = Get-Command psql -ErrorAction SilentlyContinue
$psqlPath = if ($psqlCommand) { $psqlCommand.Source } else { 'C:\Program Files\PostgreSQL\18\bin\psql.exe' }
if (!(Test-Path -LiteralPath $psqlPath)) { throw 'psql not found. Install PostgreSQL command-line tools or add its bin folder to PATH.' }
$sqlPath = Join-Path $PSScriptRoot 'bootstrap_postgres_local.sql'
Write-Host 'Local PostgreSQL setup. Enter the postgres administrator password when prompted.'
Write-Host 'Then choose separate passwords for algovisual_migrator and algovisual_app. Do not send them in chat.'
& $psqlPath -X -W -h 127.0.0.1 -p 5432 -U $AdminUser -d postgres -v ON_ERROR_STOP=1 -f $sqlPath
if ($LASTEXITCODE -ne 0) { throw 'Bootstrap stopped. If some resources were created, review them before rerunning; this script never replaces existing resources.' }
