param(
    [ValidateRange(1, 65535)]
    [int]$Port = 8080
)

$ErrorActionPreference = 'Stop'

$java = Get-Command 'java.exe' -ErrorAction SilentlyContinue
if (-not $java) {
    throw 'Java wurde nicht gefunden. Installieren Sie JDK 17 oder neuer.'
}

$previousLocation = Get-Location
$exitCode = 0
try {
    Set-Location -LiteralPath $PSScriptRoot
    $classPath = '.\web-admin-server.jar;lib\*'
    & $java.Source -cp $classPath 'de.oopexpert.security.webadmin.WebAdminServer' $Port
    $exitCode = $LASTEXITCODE
} finally {
    Set-Location -LiteralPath $previousLocation
}

exit $exitCode
