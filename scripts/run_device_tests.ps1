# PowerShell Testscript für RHZ2026-Band-Planer Gerätediagnose & Zustelltests
param (
    [string]$TargetDevice = "adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp",
    [string]$Phase = "CHECK"
)

$ErrorActionPreference = "Stop"
$AppPackage = "com.rhz2026bandplaner"

function Write-TestLog($msg) {
    $timestamp = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
    Write-Host "[$timestamp] $msg"
}

Write-TestLog "=== Start RHZ2026-Band-Planer Gerätediagnose (Target: $TargetDevice, Phase: $Phase) ==="

# Präzise Geräteerkennung
function Get-VerifiedDevice {
    param([string]$ExpectedSerial)
    Write-TestLog "Prüfe angeschlossene ADB-Geräte..."
    $rawOutput = & adb devices -l
    $lines = $rawOutput -split "`r?`n"

    $foundDevice = $false
    foreach ($line in $lines) {
        if ($line -match "^\s*(\S+)\s+(device|offline|unauthorized)\s+(.*)$") {
            $serial = $Matches[1]
            $status = $Matches[2]

            if ($serial -eq $ExpectedSerial) {
                if ($status -eq "device") {
                    Write-TestLog "Zielgerät $serial ist verbunden und autorisiert."
                    $foundDevice = $true
                } elseif ($status -eq "unauthorized") {
                    Write-Error "Zielgerät $serial ist nicht autorisiert!"
                } else {
                    Write-Error "Zielgerät $serial ist offline!"
                }
            }
        }
    }
    if (-not $foundDevice) {
        Write-Error "Erwartetes Zielgerät $ExpectedSerial wurde in 'adb devices -l' nicht gefunden oder ist nicht bereit!"
    }
}

Get-VerifiedDevice -ExpectedSerial $TargetDevice

if ($Phase -eq "CHECK") {
    Write-TestLog "Geräte-Check erfolgreich abgeschlossen."
    exit 0
}

Write-TestLog "Phasen außer CHECK erfordern manuelle Ausführung und Verifizierung über dumpsys / logcat."
