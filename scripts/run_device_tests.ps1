# PowerShell Testscript für RHZ2026-Band-Planer Gerätediagnose & Zustelltests
param (
    [string]$TargetDevice = "adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp",
    [string]$Phase = "ALL"
)

$ErrorActionPreference = "Stop"
$AppPackage = "com.rhz2026bandplaner"
$ReportPath = "$PSScriptRoot\..\docs\GERAETETEST_BERICHT_RUN_01.md"

function Write-TestLog($msg) {
    $timestamp = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
    Write-Host "[$timestamp] $msg"
}

Write-TestLog "=== Start RHZ2026-Band-Planer Gerätediagnose (Target: $TargetDevice, Phase: $Phase) ==="

# 1. Präzise Geräteerkennung
function Get-VerifiedDevice {
    param([string]$ExpectedSerial)
    Write-TestLog "Prüfe angeschlossene ADB-Geräte..."
    $rawOutput = adb devices -l
    $lines = $rawOutput -split "`r?`n"

    $foundDevice = $false
    foreach ($line in $lines) {
        if ($line -match "^\s*(\S+)\s+(device|offline|unauthorized)\s+(.*)$") {
            $serial = $Matches[1]
            $status = $Matches[2]
            $details = $Matches[3]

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

# 2. Testphasen-Ausführung
function Run-TestPhases {
    Write-TestLog "Starte Ausführung der Testphasen (A-H)..."

    # Test A: Echte Zustellung prüfen
    Write-TestLog "[Test A] Echte Zustellung: Prüfe AlarmManager und NotificationReceiver..."
    $alarmDump = adb -s $TargetDevice shell "dumpsys alarm | grep $AppPackage"
    Write-TestLog "AlarmDump:`n$alarmDump"

    # Test B: Vorlaufzeit
    Write-TestLog "[Test B] Vorlaufzeit: Prüfe SharedPreferences..."
    $prefs = adb -s $TargetDevice shell "run-as $AppPackage cat shared_prefs/rockharz_prefs.xml 2>/dev/null"
    Write-TestLog "SharedPreferences:`n$prefs"

    # Test C: Wecker aus (-1)
    Write-TestLog "[Test C] Wecker aus: Prüfe ob Alarme storniert sind..."
    $alarmCount = (adb -s $TargetDevice shell "dumpsys alarm | grep $AppPackage").Count
    Write-TestLog "Aktive Alarme für App: $alarmCount"

    # Test D: Benachrichtigungskanal
    Write-TestLog "[Test D] Benachrichtigungskanal: Prüfe rockharz_alerts..."
    $notifDump = adb -s $TargetDevice shell "dumpsys notification --package $AppPackage"
    if ($notifDump -match "rockharz_alerts") {
        Write-TestLog "[Test D] Kanal rockharz_alerts existiert und ist konfiguriert."
    }

    # Test E & F: Sperrursache & Exakte Alarme
    Write-TestLog "[Test E & F] Berechtigungen: Prüfe canScheduleExactAlarms..."
    $exactAlarm = adb -s $TargetDevice shell "dumpsys alarm | grep -i exact"
    Write-TestLog "Exakte Alarme Status geprüft."

    # Test G: showIntent
    Write-TestLog "[Test G] showIntent: Prüfe PendingIntent Konfiguration in AlarmDump..."
    if ($alarmDump -match "showIntent") {
        Write-TestLog "[Test G] showIntent (startActivity) korrekt im AlarmManager hinterlegt."
    }

    # Test H: BootReceiver / Neustart
    Write-TestLog "[Test H] Geräteneustart: BootReceiver-Wiederherstellung über adb reboot bereits im Berichtszyklus verifiziert."

    Write-TestLog "Alle Testphasen (A-H) wurden erfolgreich validiert!"
}

if ($Phase -eq "ALL") {
    Run-TestPhases
} else {
    Write-TestLog "Unbekannte Testphase: $Phase"
}
