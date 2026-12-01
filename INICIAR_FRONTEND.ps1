param([int]$PuertoBackend = 8082)
$ErrorActionPreference = 'Stop'
$env:VITE_BACKEND_URL = "http://localhost:$PuertoBackend"
Push-Location (Join-Path $PSScriptRoot 'frontend')
try {
    if (!(Test-Path node_modules)) { & npm.cmd ci; if ($LASTEXITCODE -ne 0) { throw 'No se pudieron instalar las dependencias.' } }
    & npm.cmd run dev
} finally { Pop-Location }
