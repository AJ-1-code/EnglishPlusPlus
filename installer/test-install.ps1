param([Parameter(Mandatory)][string]$Setup, [string]$Dir = 'C:\EnglishPlusPlus')
$ErrorActionPreference = 'Stop'
if (Test-Path "$Dir\english.jar") { throw "English++ is already installed in $Dir. Use a clean machine." }
$script:failures = 0
function Assert($ok, $what) {
    if ($ok) { Write-Host "PASS $what" } else { Write-Host "FAIL $what"; $script:failures++ }
}

$project = (Get-Location).Path
$Setup = (Resolve-Path $Setup).Path
Assert ((Start-Process $Setup -ArgumentList '/S', "/D=$Dir" -Wait -PassThru).ExitCode -eq 0) 'installer runs'

# pretend this computer has never heard of java
$env:JAVA_HOME = $null; $env:JDK_HOME = $null; $env:CLASSPATH = $null; $env:JAVA_TOOL_OPTIONS = $null
$env:Path = "$env:SystemRoot\System32;$env:SystemRoot;$env:SystemRoot\System32\WindowsPowerShell\v1.0;$Dir"
Assert (-not (Get-Command java -ErrorAction SilentlyContinue)) 'no java on PATH'
$userPath = [Environment]::GetEnvironmentVariable('Path', 'User') -split ';'
Assert ($userPath -contains $Dir) 'install folder added to PATH'

$work = Join-Path $env:TEMP 'epp test folder with spaces'
Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $work | Out-Null
Set-Location $work
Set-Content 'my program.epp' 'print "hello from epp".' -Encoding ascii
Assert ((& english 'my program.epp') -eq 'hello from epp') 'runs a file in a path with spaces'
Assert ((& english 'my program') -eq 'hello from epp') 'runs without the .epp ending'
Assert ([bool]((cmd /c 'english 2>&1') -match 'Usage')) 'usage text'

Set-Content 'libs.epp' "cite lists, grids, arrays, math and input.`nx equals list of 1, 2.`nprint x sum plus sqrt 9." -Encoding ascii
Assert ((& english libs.epp) -eq '6') 'standard libraries load'

Copy-Item "$Dir\examples\libraries\ShoutLib.java" .
cmd /c 'english research ShoutLib.java 2>&1' | Out-Host
Assert ($LASTEXITCODE -eq 0) 'research compiles a Java library'
Copy-Item "$Dir\examples\libraries\try_shout.epp" .
Assert (((& english try_shout.epp) -join '|') -eq 'HELLO!|ababab') 'researched library runs'

Set-Content 'bad.epp' 'print nothing plus zzz.' -Encoding ascii
$report = (cmd /c 'english bad.epp 2>&1') -join "`n"
Assert ($LASTEXITCODE -ne 0 -and $report -match 'line 1' -and $report -match '\^') 'readable error with caret'

Set-Location $project
Remove-Item "$Dir\libs\ShoutLib*.jar", "$Dir\libs\shoutlib*.jar" -ErrorAction SilentlyContinue
Start-Process "$Dir\uninstall.exe" -ArgumentList '/S', "_?=$Dir" -Wait
Assert (-not (Test-Path "$Dir\english.jar")) 'uninstall removes the program'
Assert (-not (Test-Path "$Dir\runtime")) 'uninstall removes the runtime'
$userPath = [Environment]::GetEnvironmentVariable('Path', 'User') -split ';'
Assert (-not ($userPath -contains $Dir)) 'uninstall restores PATH'
Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue

if ($script:failures) { Write-Host "$script:failures check(s) failed"; exit 1 }
Write-Host 'All installer checks passed'
exit 0
