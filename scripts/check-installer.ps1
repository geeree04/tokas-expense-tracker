<#
Installs the app from its installer, opens it with a made-up year, removes it, and looks at what is
left. Run on Windows after:  ./gradlew :desktop:packageMsi

-Picture  where to save a picture of the open window (optional)
#>
param([string]$Picture = "")

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot
$msi = Get-ChildItem "$root/desktop/build/compose/binaries/main/msi/*.msi" | Select-Object -First 1
$local = $env:LOCALAPPDATA
$app = "$local\ToKas-app\ToKas.exe"
$data = Join-Path ([IO.Path]::GetTempPath()) "tokas-installer-check"
$log = Join-Path ([IO.Path]::GetTempPath()) "tokas-installer.log"
$places = @(
    "$env:APPDATA\Microsoft\Windows\Start Menu\Programs",
    [Environment]::GetFolderPath("Desktop")
)

function Fail($text) { throw "FAILED: $text" }

function Find-Tokas {
    $found = @(Get-ChildItem $places -Recurse -Filter "*ToKas*" -ErrorAction SilentlyContinue)
    # The folder "ToKas" next to it holds the data of the person, and it stays.
    $found += @(Get-Item (Split-Path $app) -ErrorAction SilentlyContinue)
    $found | ForEach-Object FullName
}

function Invoke-Installer($action) {
    $done = Start-Process msiexec -ArgumentList $action, "`"$($msi.FullName)`"", "/qn", "/norestart", "/l*v", "`"$log`"" -Wait -PassThru
    if ($done.ExitCode -ne 0) { Fail "msiexec $action gave $($done.ExitCode)" }
}

if (-not $msi) { Fail "There is no installer yet" }
if (Find-Tokas) { Fail "ToKas is installed here already, and this check would remove it" }

"Installing $($msi.Name), $([math]::Round($msi.Length / 1MB)) MB"
Invoke-Installer "/i"
$running = $null
try {
    if (-not (Test-Path $app)) {
        # Says where it went instead.
        Select-String $log -Pattern "ToKas\.exe", "INSTALLDIR", "ALLUSERS", "MSIINSTALLPERUSER" |
            Select-Object -First 25 | ForEach-Object Line
        Fail "$app is missing"
    }
    if (@(Find-Tokas | Where-Object { $_ -like "*.lnk" }).Count -lt 2) { Fail "A shortcut is missing" }

    # Its own data folder, so that nobody's real data is touched.
    New-Item -ItemType Directory $data -Force | Out-Null
    foreach ($arguments in @("--made-up-year"), @()) {
        $env:LOCALAPPDATA = $data
        $start = @{ FilePath = $app; PassThru = $true }
        if ($arguments) { $start.ArgumentList = $arguments }
        $running = Start-Process @start
        $env:LOCALAPPDATA = $local
        $title = ""
        for ($i = 0; $i -lt 60 -and -not $title; $i++) {
            Start-Sleep 1
            $window = Get-Process ToKas -ErrorAction SilentlyContinue | Where-Object MainWindowTitle
            if ($window) { $title = @($window)[0].MainWindowTitle }
        }
        "Window: '$title'"
        if (-not $title.StartsWith("ToKas")) { Fail "No window opened" }
        Start-Sleep 5
        if ($arguments -and $Picture) {
            Add-Type -AssemblyName System.Windows.Forms, System.Drawing
            $size = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
            $bitmap = New-Object System.Drawing.Bitmap $size.Width, $size.Height
            [System.Drawing.Graphics]::FromImage($bitmap).CopyFromScreen(0, 0, 0, 0, $bitmap.Size)
            $bitmap.Save((Join-Path (Get-Location) $Picture))
        }
        if ($arguments -and (Test-Path "$data\ToKas\tokas.db")) { Fail "The made-up year was saved" }
        $window | ForEach-Object { $_.CloseMainWindow() | Out-Null }
        Start-Sleep 5
        if (Get-Process ToKas -ErrorAction SilentlyContinue) { Fail "It does not close" }
    }
    if (-not (Test-Path "$data\ToKas\tokas.db")) { Fail "The real data was not saved" }
} finally {
    $env:LOCALAPPDATA = $local
    Get-Process ToKas -ErrorAction SilentlyContinue | Where-Object Path -like "$local\ToKas-app\*" |
        Stop-Process -Force
    Invoke-Installer "/x"
    Remove-Item $log -ErrorAction SilentlyContinue
    Remove-Item $data -Recurse -Force -ErrorAction SilentlyContinue
}
$left = Find-Tokas
if ($left) { Fail "Left behind: $($left -join ', ')" }
"Installed, opened, closed and removed. Nothing is left behind."
