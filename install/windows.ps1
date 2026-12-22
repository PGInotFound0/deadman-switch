param([string]$BinaryPath, [string]$Version = '0.2.1')
$ErrorActionPreference = 'Stop'
$TaskName = 'Deadman Switch'
$InstallDir = Join-Path $env:ProgramFiles 'Deadman Switch'
$DataDir = Join-Path $env:ProgramData 'Deadman Switch'
$Release = "https://github.com/PGInotFound0/deadman-switch/releases/download/v$Version"

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principalCheck = [Security.Principal.WindowsPrincipal]::new($identity)
if (-not $principalCheck.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw 'Run this installer from an elevated PowerShell window (Run as administrator).'
}

New-Item -ItemType Directory -Force -Path $InstallDir, $DataDir | Out-Null
if ($BinaryPath) {
    if (-not (Test-Path -LiteralPath $BinaryPath)) { throw 'Bundled Windows binary is missing.' }
    if ([IO.Path]::GetFullPath($BinaryPath) -ne [IO.Path]::GetFullPath((Join-Path $InstallDir 'deadman-switch.exe'))) {
        Copy-Item -LiteralPath $BinaryPath -Destination (Join-Path $InstallDir 'deadman-switch.exe') -Force
    }
} else {
    $archive = Join-Path $env:TEMP "deadman-switch-$Version-windows-x86_64.zip"
    Invoke-WebRequest -Uri "$Release/deadman-switch-v$Version-windows-x86_64.zip" -OutFile $archive
    Expand-Archive -Path $archive -DestinationPath $InstallDir -Force
    Remove-Item $archive -Force
}

$acl = Get-Acl $DataDir
$acl.SetAccessRuleProtection($true, $false)
$acl.Access | ForEach-Object { [void]$acl.RemoveAccessRule($_) }
foreach ($account in @('SYSTEM', 'BUILTIN\Administrators')) {
    $rule = [Security.AccessControl.FileSystemAccessRule]::new($account, 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow')
    [void]$acl.AddAccessRule($rule)
}
Set-Acl -Path $DataDir -AclObject $acl

$config = Join-Path $DataDir 'deadman-switch.env'
if (-not (Test-Path $config)) {
    $token = Read-Host 'Reset token (input hidden)' -AsSecureString
    $tokenPtr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($token)
    try { $tokenValue = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($tokenPtr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($tokenPtr) }
    $webhook = Read-Host 'Discord incoming webhook URL'
    $message = Read-Host 'Message to send when the timer expires'
    $mediaUrl = Read-Host 'Optional public media URL (press Enter to skip)'
    $interval = Read-Host 'Check-in interval (default 720h)'
    if ([string]::IsNullOrWhiteSpace($interval)) { $interval = '720h' }
    if ([string]::IsNullOrWhiteSpace($tokenValue) -or [string]::IsNullOrWhiteSpace($webhook) -or [string]::IsNullOrWhiteSpace($message)) {
        throw 'Reset token, webhook URL, and message are required.'
    }
    @(
        "DMS_RESET_TOKEN=$tokenValue"
        "DMS_DISCORD_WEBHOOK=$webhook"
        "DMS_MESSAGE=$message"
        "DMS_MEDIA_URL=$mediaUrl"
        "DMS_INTERVAL=$interval"
        'DMS_LISTEN=127.0.0.1:8787'
        "DMS_STATE_FILE=$(Join-Path $DataDir 'state.json')"
    ) | Set-Content -Path $config -Encoding utf8
    $tokenValue = $null
}

$runner = Join-Path $DataDir 'run.ps1'
@'
$ErrorActionPreference = 'Stop'
$config = Join-Path $env:ProgramData 'Deadman Switch\deadman-switch.env'
foreach ($line in Get-Content -LiteralPath $config) {
    if ($line -match '^\s*(#|$)') { continue }
    $parts = $line -split '=', 2
    if ($parts.Count -ne 2) { throw 'Invalid config line in protected config.' }
    [Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1], 'Process')
}
& (Join-Path $env:ProgramFiles 'Deadman Switch\deadman-switch.exe') *>> (Join-Path $env:ProgramData 'Deadman Switch\service.log')
exit $LASTEXITCODE
'@ | Set-Content -Path $runner -Encoding utf8

$action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -NonInteractive -ExecutionPolicy Bypass -File `"$runner`""
$trigger = New-ScheduledTaskTrigger -AtStartup
$principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
$settings = New-ScheduledTaskSettingsSet -MultipleInstances IgnoreNew -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1) -StartWhenAvailable
Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Force | Out-Null
Start-ScheduledTask -TaskName $TaskName
Write-Host "Installed. Dashboard: http://localhost:8787/"
Write-Host "Configuration: $config (protected for SYSTEM and local administrators)"
