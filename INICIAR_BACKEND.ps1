param([int]$Puerto = 8082, [string]$BaseDatos = 'academia_circulo_v3')
$ErrorActionPreference = 'Stop'
if (Get-NetTCPConnection -LocalPort $Puerto -State Listen -ErrorAction SilentlyContinue) {
    throw "El puerto $Puerto está ocupado. Cierra el servidor anterior o ejecuta este archivo con -Puerto 8083."
}
$jdkAcademia = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($jdkAcademia) {
    $env:JAVA_HOME = $jdkAcademia.FullName
    $env:Path = "$env:JAVA_HOME\bin;$env:Path"
}
$env:SERVER_PORT = "$Puerto"
$env:DB_URL = "jdbc:postgresql://localhost:5432/$BaseDatos"
$env:DB_USERNAME = 'postgres'
$claveAcademia = Read-Host 'Contraseña de PostgreSQL (no se guarda en archivos)' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $claveAcademia).Password
Remove-Variable claveAcademia
Push-Location (Join-Path $PSScriptRoot 'backend')
try { & .\mvnw.cmd spring-boot:run } finally { Pop-Location; Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue }
