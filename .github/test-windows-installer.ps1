# Runs the installer the Windows build left behind silently: a full install, an upgrade to agent
# only and an uninstall, checking the service, its security descriptor, the tray app and its
# autostart entry after each.
#
# usage: test-windows-installer.ps1 [build-dir]
param([string] $BuildDir = 'agent/build')

$setup = (Get-ChildItem $BuildDir -Filter '*.exe' | Select-Object -First 1).FullName
$app = Join-Path $env:ProgramFiles 'sys-API'
$trayExe = Join-Path $app 'monitee-desktop\monitee-desktop.exe'
$runKey = 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Run'
$ace = '(A;;RPWPLCLOCRRC;;;IU)'
$failures = 0

function Check([string] $Step, [string] $Description, [bool] $Condition) {
    if (-not $Condition) {
        Write-Output "FAIL [$Step]: $Description"
        $script:failures++
    }
}

function Install([string] $Components) {
    $log = Join-Path $PWD "setup-$Components.log"
    # Start-Process -Wait would also wait for the tray app the installer starts
    $process = Start-Process $setup -PassThru -ArgumentList `
        '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/TASKS=service', "/COMPONENTS=$Components", "/LOG=$log"
    $process.WaitForExit()
    $process.ExitCode
}

function Service { Get-Service sys-api -ErrorAction SilentlyContinue }
function Sddl { (& sc.exe sdshow sys-api) -join '' }
function TrayAutostart { (Get-ItemProperty $runKey -ErrorAction SilentlyContinue).'Monitee Agent' }

Write-Output "Installer: $setup"

$status = Install 'agent,tray'
$step = 'full install'
Check $step "exits 0, got $status" ($status -eq 0)
Check $step 'installs the service' ($null -ne (Service))
Check $step 'lets interactive users start and stop it' ((Sddl).Contains($ace))
Check $step 'installs the agent' (Test-Path (Join-Path $app 'sysapi-launcher.ps1'))
Check $step 'installs the tray app' (Test-Path $trayExe)
Check $step 'starts the tray app at logon' ((TrayAutostart) -eq "`"$trayExe`"")

$status = Install 'agent'
$step = 'upgrade to agent only'
Check $step "exits 0, got $status" ($status -eq 0)
Check $step 'keeps the service' ($null -ne (Service))
Check $step 'adds the ACE only once' (([regex]::Matches((Sddl), [regex]::Escape($ace))).Count -eq 1)
Check $step 'removes the tray app' (-not (Test-Path $trayExe))
Check $step 'removes the autostart entry' ($null -eq (TrayAutostart))

(Start-Process (Join-Path $app 'unins000.exe') -PassThru -ArgumentList '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART').WaitForExit()
$deadline = (Get-Date).AddSeconds(120)
while ((Test-Path (Join-Path $app 'unins000.exe')) -and (Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 2
}
$step = 'uninstall'
Check $step 'removes the service' ($null -eq (Service))
Check $step 'removes the agent' (-not (Test-Path (Join-Path $app 'sysapi-launcher.ps1')))

if ($failures -gt 0) {
    Get-ChildItem setup-*.log | ForEach-Object { Write-Output "--- $($_.Name)"; Get-Content $_ }
    Write-Output "$failures installer check(s) failed"
    exit 1
}
Write-Output 'All installer checks passed'
