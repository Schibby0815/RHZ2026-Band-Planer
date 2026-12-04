# PowerShell Testscript für RHZ2026-Band-Planer Gerätediagnose & Zustelltests
param (
    [string]$TargetDevice = "adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp",
    [string]$Phase = "ALL"
)

$ErrorActionPreference = "Stop"
$AppPackage = "com.rhz2026bandplaner"
$ReportPath = "$PSScriptRoot\..\docs\GERAETETEST_BERICHT.md"

function Write-TestLog($msg) {
    $timestamp = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
    Write-Host "[$timestamp] $msg"
}

Write-TestLog "=== Start RHZ2026-Band-Planer Gerätediagnose (Target: $TargetDevice, Phase: $Phase) ==="

# 1. Gerät-Check
function Check-Device {
    Write-TestLog "Prüfe ADB-Verbindung zu $TargetDevice..."
    $devices = adb devices -l
    if ($devices -notmatch [regex]::Escape($TargetDevice)) {
        Write-Error "Zielgerät $TargetDevice nicht in 'adb devices' gefunden! Verfügbare Geräte:`n$devices"
    }

    $model = adb -s $TargetDevice shell "getprop ro.product.model"
    $androidVer = adb -s $TargetDevice shell "getprop ro.build.version.release"
    $sdkVer = adb -s $TargetDevice shell "getprop ro.build.version.sdk"

    Write-TestLog "Zielgerät bestätigt: Modell=$model, Android=$androidVer, API=$sdkVer"
    return @{ Model = $model.Trim(); Android = $androidVer.Trim(); SDK = $sdkVer.Trim() }
}

$deviceInfo = Check-Device

if ($Phase -eq "CHECK") {
    Write-TestLog "Geräte-Check abgeschlossen."
    exit 0
}

# 2. Backup SharedPreferences
function Backup-Preferences {
    Write-TestLog "Sichere SharedPreferences..."
    $prefsXml = adb -s $TargetDevice shell "run-as $AppPackage cat shared_prefs/rockharz_prefs.xml 2>/dev/null"
    Write-TestLog "Ursprüngliche SharedPreferences:`n$prefsXml"
    return $prefsXml
}

# 3. Hilfsfunktion zur Prüfung aktiver Benachrichtigungen
function Get-ActiveNotifications {
    $dumpsys = adb -s $TargetDevice shell "dumpsys notification --package $AppPackage"
    return $dumpsys
}

Write-TestLog "Testskript-Initialisierung erfolgreich."
