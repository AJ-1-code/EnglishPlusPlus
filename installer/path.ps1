param([Parameter(Mandatory)][ValidateSet('add','remove')][string]$Action, [Parameter(Mandatory)][string]$Dir)
$ErrorActionPreference = 'Stop'

# editing PATH. one wrong move and windows forgets what notepad is
$key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment', $true)
$current = [string]$key.GetValue('Path', '', 'DoNotExpandEnvironmentNames')
$parts = @($current -split ';' | Where-Object { $_ -and $_.TrimEnd('\') -ne $Dir.TrimEnd('\') })
if ($Action -eq 'add') { $parts += $Dir }
$key.SetValue('Path', ($parts -join ';'), 'ExpandString')
$key.Close()

[Environment]::SetEnvironmentVariable('EPP_PATH_REFRESH', '1', 'User')
[Environment]::SetEnvironmentVariable('EPP_PATH_REFRESH', $null, 'User')
