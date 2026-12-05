param(
    [string]$GameDir = 'D:\MinecraftInstances\TFC-Wild-Fire-0.3.9',
    [string]$Version = '1.20.1-forge-47.4.23',
    [string]$Java = 'C:\Users\l1518\.jdks\jbr-17.0.14\bin\java.exe',
    [string]$ReportDir = 'D:\IDEA\FastEngine\build\mcbench\reports\probe',
    [int]$MemoryMb = 8192,
    [int]$MaxSeconds = 900,
    [int]$PostReportSeconds = 3,
    [switch]$KeepRunning,
    [string[]]$JvmArgs = @()
)

$ErrorActionPreference = 'Stop'
$extraJvmArgs = @()
foreach ($argument in $JvmArgs) {
    $extraJvmArgs += $argument -split ','
}
$launcherRoot = 'E:\Minecraft\.minecraft'
$versionsDir = Join-Path $launcherRoot 'versions'
$librariesDir = Join-Path $launcherRoot 'libraries'
$assetsDir = Join-Path $launcherRoot 'assets'
$vanillaDir = Join-Path $versionsDir '1.20.1'
$nativesDir = Join-Path $GameDir 'natives-47.4.23'
$runDir = Join-Path 'D:\IDEA\FastEngine\build\mcbench' 'launch'
$argFile = Join-Path $runDir 'java-args.txt'
$stdoutFile = Join-Path $runDir 'stdout.log'
$stderrFile = Join-Path $runDir 'stderr.log'

New-Item -ItemType Directory -Force -Path $nativesDir, $runDir, $ReportDir | Out-Null
Get-ChildItem $nativesDir -File -ErrorAction SilentlyContinue | Remove-Item -Force

function Get-HostSnapshot {
    $processor = Get-CimInstance Win32_Processor | Select-Object -First 1
    $os = Get-CimInstance Win32_OperatingSystem
    $java = Get-Process java, javaw -ErrorAction SilentlyContinue | ForEach-Object {
        [pscustomobject]@{
            id = $_.Id
            cpuSeconds = [math]::Round($_.CPU, 2)
            workingSetMiB = [math]::Round($_.WorkingSet64 / 1MB, 1)
            startTime = $_.StartTime.ToString('o')
            path = $_.Path
        }
    }
    [pscustomobject]@{
        timestamp = (Get-Date).ToString('o')
        cpuLoadPercent = $processor.LoadPercentage
        freePhysicalMemoryMiB = [math]::Round($os.FreePhysicalMemory / 1024, 1)
        javaProcesses = @($java)
    }
}

function Test-RuleMatch($rule) {
    $match = $true
    if ($rule.os) {
        if ($rule.os.name -and $rule.os.name -ne 'windows') {
            $match = $false
        }
        if ($rule.os.arch -and $rule.os.arch -ne 'x86_64') {
            $match = $false
        }
    }
    if ($rule.features) {
        $match = $false
    }
    return $match
}

function Test-LibraryAllowed($library) {
    if (-not $library.rules) {
        return $true
    }
    $allowed = $false
    foreach ($rule in $library.rules) {
        if (Test-RuleMatch $rule) {
            $allowed = $rule.action -eq 'allow'
        }
    }
    return $allowed
}

$versionJson = Get-Content -Raw (Join-Path (Join-Path $versionsDir $Version) ($Version + '.json')) | ConvertFrom-Json
$parentJson = Get-Content -Raw (Join-Path $vanillaDir '1.20.1.json') | ConvertFrom-Json
$libraries = @($parentJson.libraries) + @($versionJson.libraries)
$jvmArguments = @()
foreach ($argument in @($parentJson.arguments.jvm) + @($versionJson.arguments.jvm)) {
    if ($argument -is [string]) {
        $jvmArguments += $argument
    } elseif (Test-RuleMatch $argument.rules[0]) {
        $jvmArguments += @($argument.value)
    }
}

$classpathEntries = New-Object System.Collections.Generic.List[string]
foreach ($library in $libraries) {
    if ((Test-LibraryAllowed $library) -and $library.downloads.artifact.path) {
        $path = Join-Path $librariesDir $library.downloads.artifact.path
        $classpathEntries.Add($path)
        if ($library.name -match ':natives-windows$') {
            Add-Type -AssemblyName System.IO.Compression.FileSystem
            $zip = [System.IO.Compression.ZipFile]::OpenRead($path)
            foreach ($entry in $zip.Entries) {
                if (-not $entry.FullName.StartsWith('META-INF/') -and -not $entry.FullName.EndsWith('/')) {
                    $target = Join-Path $nativesDir $entry.FullName
                    New-Item -ItemType Directory -Force -Path (Split-Path $target -Parent) | Out-Null
                    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
                }
            }
            $zip.Dispose()
        }
    }
}
$classpathEntries.Add((Join-Path $vanillaDir '1.20.1.jar'))

$classpath = $classpathEntries -join ';'
$gameArguments = @(
    '--username', 'FastEngineBench',
    '--version', $Version,
    '--gameDir', $GameDir,
    '--assetsDir', $assetsDir,
    '--assetIndex', '5',
    '--uuid', '00000000000000000000000000000000',
    '--accessToken', '0',
    '--clientId', '0',
    '--xuid', '0',
    '--userType', 'legacy',
    '--versionType', 'release'
) + @($versionJson.arguments.game)

$replacements = @{
    '${natives_directory}' = $nativesDir
    '${launcher_name}' = 'FastEngineBench'
    '${launcher_version}' = '1'
    '${classpath}' = $classpath
    '${classpath_separator}' = ';'
    '${library_directory}' = $librariesDir
    '${version_name}' = '1.20.1'
}

$arguments = @(
    '-Xms4G',
    "-Xmx${MemoryMb}M",
    '-XX:+UseG1GC',
    '-XX:+ParallelRefProcEnabled',
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:MaxGCPauseMillis=200',
    '-XX:G1NewSizePercent=30',
    '-XX:G1MaxNewSizePercent=40',
    '-XX:G1HeapRegionSize=8M',
    '-XX:G1ReservePercent=20',
    '-XX:G1HeapWastePercent=5',
    '-XX:G1MixedGCCountTarget=4',
    '-XX:InitiatingHeapOccupancyPercent=15',
    '-XX:G1MixedGCLiveThresholdPercent=90',
    '-XX:G1RSetUpdatingPauseTimePercent=5',
    '-XX:SurvivorRatio=32',
    '-XX:MaxTenuringThreshold=1',
    "-Dlog4j.configurationFile=file:///$(Join-Path $assetsDir 'log_configs\client-1.12.xml')",
    '-Dforge.logging.console.level=info',
    "-Dfastengine.reportDir=$ReportDir",
    '-Dfastengine.timeoutSeconds=840'
) + $extraJvmArgs + $jvmArguments + @($versionJson.mainClass) + $gameArguments

$argLines = foreach ($argument in $arguments) {
    $value = [string]$argument
    foreach ($key in $replacements.Keys) {
        $value = $value.Replace($key, [string]$replacements[$key])
    }
    $value = $value.Replace('\', '/')
    if ($value -match '\s') {
        '"' + $value + '"'
    } else {
        $value
    }
}
[System.IO.File]::WriteAllLines($argFile, $argLines, (New-Object System.Text.UTF8Encoding($false)))

$latestReport = Join-Path $ReportDir 'latest.md'
$started = Get-Date
$hostBefore = Get-HostSnapshot
$process = Start-Process -FilePath $Java -ArgumentList ('@' + $argFile) -WorkingDirectory $GameDir -RedirectStandardOutput $stdoutFile -RedirectStandardError $stderrFile -PassThru -NoNewWindow
Write-Output "PID=$($process.Id) started=$($started.ToString('o'))"

if ($KeepRunning) {
    $process.WaitForExit()
} else {
    while (-not $process.HasExited -and ((Get-Date) - $started).TotalSeconds -lt $MaxSeconds) {
        Start-Sleep -Seconds 2
        if ((Test-Path $latestReport) -and (Get-Item $latestReport).LastWriteTime -gt $started) {
            Start-Sleep -Seconds $PostReportSeconds
            break
        }
    }
}

$elapsed = ((Get-Date) - $started).TotalSeconds
if (-not $KeepRunning -and -not $process.HasExited) {
    Stop-Process -Id $process.Id -Force
}
$hostAfter = Get-HostSnapshot
[pscustomobject]@{
    started = $started.ToString('o')
    elapsedSeconds = [math]::Round($elapsed, 2)
    gamePid = $process.Id
    before = $hostBefore
    after = $hostAfter
} | ConvertTo-Json -Depth 6 | Set-Content -Encoding UTF8 (Join-Path $ReportDir 'host.json')
Write-Output "elapsed=$([math]::Round($elapsed, 2)) exited=$($process.HasExited) report=$((Test-Path $latestReport))"
if (Test-Path $latestReport) {
    Get-Item $latestReport | Select-Object FullName, Length, LastWriteTime | Format-List
}
