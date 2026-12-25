#!/usr/bin/env pwsh
#
# usage: service-control-test.ps1
# Runs src/win/scripts/grant-service-control.ps1 with a fake sc.exe, whose output and exit codes
# each case picks through $fakeSdshow, $fakeSdshowExit and $fakeSdsetExit.

$repo = Resolve-Path (Join-Path $PSScriptRoot '../../..')
$script = Join-Path $repo 'src/win/scripts/grant-service-control.ps1'
$failures = 0

$defaultDacl = 'D:(A;;CCLCSWRPWPDTLOCRRC;;;SY)(A;;CCDCLCSWRPWPDTLOCRSDRCWDWO;;;BA)(A;;CCLCSWLOCRRC;;;IU)(A;;CCLCSWLOCRRC;;;SU)'
$defaultSacl = 'S:(AU;FA;CCDCLCSWRPWPDTLOCRSDRCWDWO;;;WD)'
$ace = '(A;;LCRPWPLOCRRC;;;IU)'

function sc.exe {
    $global:scCalls += , ($args -join ' ')
    if ($args[0] -eq 'sdshow') {
        $global:LASTEXITCODE = $global:fakeSdshowExit
        '', $global:fakeSdshow
    } else {
        $global:LASTEXITCODE = $global:fakeSdsetExit
        '[SC] SetServiceObjectSecurity SUCCESS'
    }
}

function Reset-Fakes {
    $global:scCalls = @()
    $global:fakeSdshow = "$defaultDacl$defaultSacl"
    $global:fakeSdshowExit = 0
    $global:fakeSdsetExit = 0
}

function Check([string] $Case, [string] $Description, [bool] $Condition) {
    if (-not $Condition) {
        Write-Output "FAIL [$Case]: $Description"
        Write-Output ($global:scCalls | ForEach-Object { "    | sc.exe $_" })
        $script:failures++
    }
}

. $script
Reset-Fakes

@(
    @{ Case = 'adds the ACE at the end of the DACL, before the SACL'; Sddl = "$defaultDacl$defaultSacl"; Expected = "$defaultDacl$ace$defaultSacl" },
    @{ Case = 'appends the ACE when there is no SACL'; Sddl = $defaultDacl; Expected = "$defaultDacl$ace" },
    @{ Case = 'keeps a DACL that already has the ACE'; Sddl = "$defaultDacl$ace$defaultSacl"; Expected = "$defaultDacl$ace$defaultSacl" },
    @{ Case = 'keeps the DACL flags'; Sddl = "D:AI(A;;CC;;;SY)$defaultSacl"; Expected = "D:AI(A;;CC;;;SY)$ace$defaultSacl" }
) | ForEach-Object {
    # Given
    $sddl = $_.Sddl

    # When
    $result = Add-InteractiveUsersAce $sddl

    # Then
    Check $_.Case "gives $($_.Expected), got $result" ($result -eq $_.Expected)
}

& {
    # Given
    Reset-Fakes

    # When
    & $script -Service sys-api
    $status = $LASTEXITCODE

    # Then
    $case = 'sets the extended security descriptor on the service'
    Check $case 'exits 0' ($status -eq 0)
    Check $case 'reads the current descriptor first' ($scCalls[0] -eq 'sdshow sys-api')
    Check $case 'writes it back with the ACE' ($scCalls[1] -eq "sdset sys-api $defaultDacl$ace$defaultSacl")
}

& {
    # Given
    Reset-Fakes
    $global:fakeSdshowExit = 1060

    # When
    & $script -Service sys-api
    $status = $LASTEXITCODE

    # Then
    $case = 'leaves a service it cannot read alone'
    Check $case 'exits with the sdshow exit code' ($status -eq 1060)
    Check $case 'does not call sdset' ($scCalls.Count -eq 1)
}

& {
    # Given
    Reset-Fakes
    $global:fakeSdsetExit = 5

    # When
    & $script -Service sys-api
    $status = $LASTEXITCODE

    # Then
    Check 'reports a failed sdset' 'exits with the sdset exit code' ($status -eq 5)
}

if ($failures -gt 0) {
    Write-Output "$failures Windows service control check(s) failed"
    exit 1
}
Write-Output 'All Windows service control checks passed'
exit 0
