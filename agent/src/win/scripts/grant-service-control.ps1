param([string] $Service = 'sys-api')

$interactiveUsersAce = '(A;;RPWPLCLOCRRC;;;IU)'

function Add-InteractiveUsersAce([string] $Sddl) {
    $saclStart = $Sddl.IndexOf('S:')
    if ($Sddl.Contains($interactiveUsersAce)) {
        $Sddl
    } elseif ($saclStart -lt 0) {
        $Sddl + $interactiveUsersAce
    } else {
        $Sddl.Insert($saclStart, $interactiveUsersAce)
    }
}

function Grant-ServiceControl {
    $sddl = ((& sc.exe sdshow $Service) -join '').Trim()
    if ($LASTEXITCODE -eq 0) {
        & sc.exe sdset $Service (Add-InteractiveUsersAce $sddl) | Out-Null
    }
    $LASTEXITCODE
}

if ($MyInvocation.InvocationName -ne '.') {
    exit (Grant-ServiceControl)
}
