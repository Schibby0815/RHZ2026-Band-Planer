#requires -Version 7.2
# Windows launcher. One fresh process per explicit unittest factory.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Python,
    [ValidateSet('32','33','both')][string]$Selection = 'both'
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$total = [Diagnostics.Stopwatch]::StartNew()
$root = [IO.Path]::GetFullPath("$PSScriptRoot/../..")
$manifest = 'scripts/tests/signing_probe.sha256'
$fixture = 'scripts/tests/signing_probe.py'
$pythonExe = (Get-Item -LiteralPath $Python).FullName
$expected = [ordered]@{}

# The two pins are for LF bytes. Update only after reviewing a new reference.
$pin = '88c6c46162e39b8de41b9aea57ca18c86341514ff739e9cf16ef8e62ff7db47f'
$helperPin = '14416d9d1fa783c77a7f3c8f69680270af87a51ac45341fe7dde02c00aa83767'

function Get-ProbeDigest([byte[]]$Bytes) {
    [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($Bytes)).ToLowerInvariant()
}

function Get-ProbeBytes([string]$Base, [string]$Path) {
    $file = Join-Path $Base $Path
    if (![IO.File]::Exists($file)) { throw "Missing input: $Path" }
    if ([IO.File]::GetAttributes($file) -band [IO.FileAttributes]::ReparsePoint) {
        throw "Linked input: $Path"
    }
    return ,([IO.File]::ReadAllBytes($file))
}

function ConvertTo-ProbeLF([byte[]]$Bytes, [string]$Path) {
    # Latin1 is a reversible byte mapping. Never decode UTF-8, trim or remove a BOM.
    $text = [Text.Encoding]::Latin1.GetString($Bytes)
    if (!$text.Contains("`r")) { return ,$Bytes }
    $lf = $text.Replace("`r`n", "`n")
    if ($lf.Contains("`r") -or !$lf.Replace("`n", "`r`n").Equals($text)) {
        throw "Bad line endings: $Path"
    }
    return ,([Text.Encoding]::Latin1.GetBytes($lf))
}

$manifestBytes = ConvertTo-ProbeLF (Get-ProbeBytes $root $manifest) $manifest
if ((Get-ProbeDigest $manifestBytes) -cne $pin) { throw 'Unexpected inventory' }
$lines = [Text.Encoding]::ASCII.GetString($manifestBytes).Split("`n")
if ($lines.Count -ne 72 -or $lines[-1] -cne '') { throw 'Invalid inventory entry' }
foreach ($line in $lines[0..70]) {
    if ($line -cnotmatch '^([a-f0-9]{64})  ((?:app|scripts)/[A-Za-z0-9_./-]+)$' -or
        $line.Contains('..') -or $expected.Contains($Matches[2])) { throw 'Invalid inventory entry' }
    $expected.Add($Matches[2], $Matches[1])
}
$modules = @($expected.Keys | Where-Object { $_.EndsWith('.py') })
$expected.Add($manifest, $pin)
$expected.Add($fixture, $helperPin)
# Scope is limited to entries of the pinned list plus the two named test tools.
$textPaths = @($modules) + @($expected.Keys | Where-Object {
    $_ -clike 'app/src/main/resources/schema/*.schema.json'
}) + @($fixture, $manifest)

function Test-ProbeInputs([string]$Base, [string]$Destination, [switch]$Canonical) {
    $raw = [ordered]@{}
    foreach ($path in $expected.Keys) {
        $bytes = Get-ProbeBytes $Base $path
        $raw[$path] = Get-ProbeDigest $bytes
        if (!$Canonical -and $path -cin $textPaths) {
            $bytes = ConvertTo-ProbeLF $bytes $path
        }
        if ((Get-ProbeDigest $bytes) -cne $expected[$path]) { throw "Input mismatch: $path" }
        if ($Destination) {
            $dest = Join-Path $Destination $path
            $null = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($dest))
            $stream = [IO.File]::Open($dest, 'CreateNew', 'Write', 'None')
            try { $stream.Write($bytes) } finally { $stream.Dispose() }
        }
    }
    # Bind the actual raw measurements in manifest order, then list and fixture.
    $rows = foreach ($path in $raw.Keys) { "$($raw[$path])  $path`n" }
    Get-ProbeDigest ([Text.Encoding]::ASCII.GetBytes($rows -join ''))
}

$launcherBytes = [IO.File]::ReadAllBytes($PSCommandPath)
$launcherRaw = Get-ProbeDigest $launcherBytes
$launcherLF = Get-ProbeDigest (ConvertTo-ProbeLF $launcherBytes 'launcher')

function Invoke-ProbeCase([string]$Number) {
    $timer = [Diagnostics.Stopwatch]::StartNew()
    if ((Get-ProbeDigest ([IO.File]::ReadAllBytes($PSCommandPath))) -cne $launcherRaw) {
        throw 'Changed bytes: launcher'
    }
    $lab = Join-Path ([IO.Path]::GetTempPath()) ('rhz-probe-' + [guid]::NewGuid().ToString('N'))
    $copy = Join-Path $lab 'input'
    $work = Join-Path $lab 'work'
    $copyBefore = $null
    $null = New-Item -ItemType Directory -Path $lab
    try {
        $null = [IO.Directory]::CreateDirectory($work)
        $before = Test-ProbeInputs $root -Destination $copy
        $copyBefore = Test-ProbeInputs $copy -Canonical
        $start = [Diagnostics.ProcessStartInfo]::new()
        $start.FileName = $pythonExe
        $start.Arguments = "-E -s -B -m unittest -v signing_probe.case$Number"
        $start.WorkingDirectory = Join-Path $copy 'scripts/tests'
        $start.UseShellExecute = $false
        $start.RedirectStandardOutput = $true
        $start.RedirectStandardError = $true
        $start.EnvironmentVariables.Clear()
        $start.EnvironmentVariables['SystemRoot'] = $env:SystemRoot
        $start.EnvironmentVariables['TEMP'] = $work
        $start.EnvironmentVariables['TMP'] = $work
        $clock = [Diagnostics.Stopwatch]::StartNew()
        $child = [Diagnostics.Process]::Start($start)
        try {
            $stdout = $child.StandardOutput.ReadToEndAsync()
            $stderr = $child.StandardError.ReadToEndAsync()
            $peak = 0L
            while (-not $child.WaitForExit(20)) {
                $child.Refresh()
                try { $peak = [Math]::Max($peak, $child.PeakWorkingSet64) }
                catch [InvalidOperationException] { if (-not $child.HasExited) { throw } }
                if ($clock.Elapsed.TotalSeconds -gt 120) { throw 'Probe timeout' }
            }
            $clock.Stop()
            $code = $child.ExitCode
            if ($code -ne 0) {
                # Never relay tracebacks, environment, arguments or test data.
                $kind = [regex]::Match($stderr.Result, '(?m)^\w+(Error|Exception):').Value
                throw "Test $Number failed ($code) $kind"
            }
            $data = $stdout.Result | ConvertFrom-Json
            if ($data.tests -ne 1 -or $data.skipped -ne 0 -or
                (Compare-Object $modules $data.modules -CaseSensitive)) { throw 'Unexpected execution' }
        } finally {
            if (-not $child.HasExited) { $child.Kill(); $child.WaitForExit() }
            $child.Dispose()
        }
    } finally {
        try {
            if ($null -ne $copyBefore) {
                $after = Test-ProbeInputs $root
                $copyAfter = Test-ProbeInputs $copy -Canonical
                if ($before -cne $after -or $copyBefore -cne $copyAfter -or
                    (Get-ProbeDigest ([IO.File]::ReadAllBytes($PSCommandPath))) -cne $launcherRaw) {
                    throw 'Changed bytes during test'
                }
            }
            if ($null -ne $copyBefore -and
                [IO.Directory]::GetFiles($copy, '*', 'AllDirectories').Length -ne $expected.Count) {
                throw 'Extra files in copy'
            }
        } finally {
            [IO.Directory]::Delete($lab, $true)
            if (Test-Path -LiteralPath $lab) { throw 'Lab cleanup failed' }
        }
    }
    [ordered]@{
        result = $data; exitCode = $code; processMs = $clock.Elapsed.TotalMilliseconds
        sampledPeakWorkingSetBytes = $peak; labRemoved = $true
        originalBefore = $before; originalAfter = $after
        copyBefore = $copyBefore; copyAfter = $copyAfter
        caseMs = $timer.Elapsed.TotalMilliseconds
    }
}

$numbers = if ($Selection -eq 'both') { '32','33' } else { $Selection }
$results = @(foreach ($number in $numbers) { Invoke-ProbeCase $number })
$keys = @($results | ForEach-Object { $_.result.publicSha256 })
if (@($keys | Sort-Object -Unique).Count -ne $keys.Count) { throw 'Repeated test key' }
[ordered]@{
    selection = $Selection; cases = $results; fixtureSha256 = $expected[$fixture]
    inventorySha256 = $pin; launcherSha256 = $launcherLF; launcherRawSha256 = $launcherRaw
    rawHashOrder = 'SHA256 of 73 ASCII lines: lowercase SHA256, two spaces, path, LF. Inventory order, list, fixture.'
    programMs = $total.Elapsed.TotalMilliseconds
} | ConvertTo-Json -Depth 8
