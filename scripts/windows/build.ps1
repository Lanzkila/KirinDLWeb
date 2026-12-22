Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Assert-Command {
    param([Parameter(Mandatory = $true)][string]$Name)

    if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
        throw "Required command '$Name' was not found in PATH."
    }
}

Assert-Command -Name "java"
Assert-Command -Name "gradle"

$javaVersionOutput = (& java -version 2>&1 | Out-String)
if ($LASTEXITCODE -ne 0) {
    throw "Unable to read the installed Java version."
}
if ($javaVersionOutput -notmatch 'version "21') {
    throw "KirinDL Desktop requires JDK 21. Detected: $javaVersionOutput"
}

Write-Host "Running desktop tests..."
gradle :desktopApp:test --no-daemon --stacktrace
if ($LASTEXITCODE -ne 0) {
    throw "Desktop tests failed."
}

Write-Host "Creating Windows EXE and MSI installers..."
gradle :desktopApp:packageExe :desktopApp:packageMsi --no-daemon --stacktrace
if ($LASTEXITCODE -ne 0) {
    throw "Windows installer packaging failed."
}

Write-Host "Desktop installer tasks completed."
