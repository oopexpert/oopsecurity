$ErrorActionPreference = 'Stop'

$composeFile = Join-Path $PSScriptRoot '..\docker-compose.postgres-test.yml'
if (-not (Test-Path -LiteralPath $composeFile)) {
    throw 'Die PostgreSQL-Test-Compose-Datei wurde nicht gefunden.'
}

$envFile = Join-Path $env:USERPROFILE '.agent-env\java-maven.ps1'
if (Test-Path -LiteralPath $envFile) {
    . $envFile
}

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    throw 'Maven wurde nicht gefunden. Build-Umgebung gemaess AGENTS.md konfigurieren.'
}
if (-not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    throw 'JAVA_HOME muss auf ein JDK 17 oder neuer zeigen.'
}
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    throw 'Docker wurde nicht gefunden.'
}

$containerInfo = docker inspect --format '{{.Config.Image}}|{{.State.Running}}|{{json .NetworkSettings.Ports}}' security-postgres-test-v18 2>$null
if ($LASTEXITCODE -eq 0) {
    if (-not $containerInfo.StartsWith('postgres:18-alpine|true|') -or -not $containerInfo.Contains('55433')) {
        throw 'Der vorhandene Container security-postgres-test-v18 entspricht nicht der lokalen PostgreSQL-18-Testinstanz.'
    }
} else {
    docker compose -f $composeFile up -d
    if ($LASTEXITCODE -ne 0) {
        throw 'Die lokale PostgreSQL-18-Testinstanz konnte nicht gestartet werden.'
    }
}

mvn -o '-Dsecurity.postgres.restore.rehearsal=true' '-Dtest=PostgresRestoreRehearsalTest' test
if ($LASTEXITCODE -ne 0) {
    throw 'Der PostgreSQL-Restore-Rehearsal ist fehlgeschlagen.'
}
