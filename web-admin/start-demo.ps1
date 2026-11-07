param(
    [ValidateRange(1, 65535)]
    [int]$ServerPort = 8081,

    [ValidateRange(1, 65535)]
    [int]$FrontendPort = 5175,

    [switch]$Check
)

$ErrorActionPreference = 'Stop'

$serverDirectory = Join-Path $PSScriptRoot 'server'
$frontendDirectory = Join-Path $PSScriptRoot 'frontend'
$classpathFile = Join-Path $serverDirectory 'target\classpath.txt'
$serverClasses = Join-Path $serverDirectory 'target\classes'
$javaMainClass = 'de.oopexpert.security.webadmin.WebAdminServer'
$viteCli = Join-Path $frontendDirectory 'node_modules\vite\bin\vite.js'
$viteOutput = Join-Path $env:TEMP 'security-web-admin-vite.out.log'
$viteError = Join-Path $env:TEMP 'security-web-admin-vite.err.log'

$frontendProcess = $null
$serverProcess = $null
$previousApiTarget = $env:WEB_ADMIN_API_TARGET

function Test-PortAvailable {
    param([int]$Port)

    $listener = $null
    try {
        $listener = New-Object System.Net.Sockets.TcpListener([System.Net.IPAddress]::Loopback, $Port)
        $listener.Start()
        return $true
    } catch [System.Net.Sockets.SocketException] {
        return $false
    } finally {
        if ($null -ne $listener) {
            $listener.Stop()
        }
    }
}

function Wait-ForHttp {
    param(
        [string]$Url,
        [int]$ExpectedStatus,
        [int]$TimeoutSeconds = 20
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $response = Invoke-WebRequest -Uri $Url -Method Get -TimeoutSec 2 -UseBasicParsing
            if ([int]$response.StatusCode -eq $ExpectedStatus) {
                return $response
            }
        } catch {
            if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq $ExpectedStatus) {
                return $_.Exception.Response
            }
        }
        Start-Sleep -Milliseconds 500
    }

    throw "Der Dienst unter $Url wurde nicht rechtzeitig erreichbar."
}

function Stop-OwnedProcess {
    param([System.Diagnostics.Process]$Process)

    if ($null -ne $Process) {
        try {
            if (-not $Process.HasExited) {
                Stop-Process -Id $Process.Id -Force -ErrorAction Stop
                $Process.WaitForExit(5000) | Out-Null
            }
        } catch {
            Write-Warning "Der eigene Demo-Prozess $($Process.Id) konnte nicht beendet werden: $($_.Exception.Message)"
        }
    }
}

function Assert-Prerequisites {
    if ($ServerPort -eq $FrontendPort) {
        throw 'Backend- und Frontend-Port muessen unterschiedlich sein.'
    }

    $java = Get-Command 'java.exe' -ErrorAction SilentlyContinue
    if (-not $java) {
        throw 'Java wurde nicht gefunden. Installieren Sie JDK 17 oder neuer und starten Sie PowerShell neu.'
    }

    $node = Get-Command 'node.exe' -ErrorAction SilentlyContinue
    if (-not $node) {
        throw 'Node.js wurde nicht gefunden. Installieren Sie Node.js 22.12 oder neuer.'
    }

    $nodeVersionText = (& $node.Source --version | Out-String).Trim().TrimStart('v')
    $nodeVersion = [version]::Parse($nodeVersionText)
    if ($nodeVersion -lt [version]'22.12') {
        throw "Node.js 22.12 oder neuer wird benoetigt; gefunden wurde $nodeVersionText."
    }

    foreach ($requiredPath in @($classpathFile, $serverClasses, $viteCli)) {
        if (-not (Test-Path -LiteralPath $requiredPath)) {
            throw "Benötigte Builddatei fehlt: $requiredPath. Folgen Sie zuerst den Buildhinweisen in README.md."
        }
    }

    $classPath = (Get-Content -LiteralPath $classpathFile -Raw).Trim()
    if ([string]::IsNullOrWhiteSpace($classPath)) {
        throw "Der Maven-Classpath ist leer: $classpathFile. Erzeugen Sie ihn mit Maven gemaess README.md."
    }

    if (-not (Test-Path -LiteralPath (Join-Path $serverClasses 'de\oopexpert\security\webadmin\WebAdminServer.class'))) {
        throw 'Die Serverklassen fehlen. Fuehren Sie zuerst `mvn package` im Verzeichnis web-admin\server aus.'
    }

    foreach ($port in @($ServerPort, $FrontendPort)) {
        if (-not (Test-PortAvailable -Port $port)) {
            throw "Port $port ist bereits belegt. Es wird kein vorhandener Prozess beendet. Waehlen Sie freie Ports mit -ServerPort und -FrontendPort."
        }
    }

    return @{
        Java = $java.Source
        Node = $node.Source
        ClassPath = "$serverClasses;$classPath"
    }
}

try {
    if (-not $Check -and ([Console]::IsInputRedirected -or [Console]::IsOutputRedirected)) {
        throw 'Bitte starten Sie das Skript direkt in einem interaktiven PowerShell-Terminal. Das Serverterminal muss das Initialpasswort anzeigen koennen.'
    }

    $prerequisites = Assert-Prerequisites
    Write-Host "Voraussetzungen bereit. Backend-Port: $ServerPort; Frontend-Port: $FrontendPort."

    if ($Check) {
        Write-Host 'Pruefung abgeschlossen; es wurden keine Prozesse gestartet.'
        return
    }

    $env:WEB_ADMIN_API_TARGET = "http://127.0.0.1:$ServerPort"
    $frontendArguments = @(
        $viteCli,
        '--host', '127.0.0.1',
        '--port', "$FrontendPort",
        '--strictPort'
    )
    $frontendProcess = Start-Process -FilePath $prerequisites.Node `
        -ArgumentList $frontendArguments `
        -WorkingDirectory $frontendDirectory `
        -WindowStyle Hidden `
        -RedirectStandardOutput $viteOutput `
        -RedirectStandardError $viteError `
        -PassThru

    Wait-ForHttp -Url "http://127.0.0.1:$FrontendPort/" -ExpectedStatus 200 | Out-Null
    if ($frontendProcess.HasExited) {
        throw "Der Frontend-Server wurde beendet. Details: $viteError"
    }

    Write-Host "Oberflaeche bereit: http://127.0.0.1:$FrontendPort/"
    Write-Host 'Der Java-Server startet im selben Terminal; sein Initialpasswort wird nur hier einmalig angezeigt.'
    Write-Host 'Zum Beenden Ctrl+C druecken. Dabei werden nur die von diesem Skript gestarteten Prozesse beendet.'

    $serverArguments = @(
        '-cp',
        ('"' + $prerequisites.ClassPath + '"'),
        $javaMainClass,
        "$ServerPort"
    )
    $serverProcess = Start-Process -FilePath $prerequisites.Java `
        -ArgumentList $serverArguments `
        -WorkingDirectory $serverDirectory `
        -NoNewWindow `
        -PassThru

    Start-Sleep -Seconds 1
    if ($serverProcess.HasExited) {
        throw 'Der Java-Server konnte nicht gestartet werden. Starten Sie das Skript direkt in einem interaktiven PowerShell-Terminal.'
    }

    Wait-ForHttp -Url "http://127.0.0.1:$ServerPort/api/v1/auth/current" -ExpectedStatus 200 | Out-Null
    Wait-ForHttp -Url "http://127.0.0.1:$FrontendPort/api/v1/auth/current" -ExpectedStatus 200 | Out-Null

    Write-Host "Backend und Proxy erfolgreich geprueft: http://127.0.0.1:$ServerPort/"
    Write-Host "Demo laeuft: http://127.0.0.1:$FrontendPort/"
    Wait-Process -Id $serverProcess.Id
} finally {
    $env:WEB_ADMIN_API_TARGET = $previousApiTarget
    Stop-OwnedProcess -Process $serverProcess
    Stop-OwnedProcess -Process $frontendProcess
}
