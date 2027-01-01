$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a JDK 21 folder.' }
$jdk = Join-Path $env:JAVA_HOME 'bin'
$nsis = Get-Command makensis -ErrorAction SilentlyContinue
$makensis = if ($nsis) { $nsis.Source } else { "${env:ProgramFiles(x86)}\NSIS\makensis.exe" }
if (-not (Test-Path $makensis)) { throw 'Install NSIS 3 first: https://nsis.sourceforge.io' }

# powershell doesnt stop on errors unless you beg
function Check { if ($LASTEXITCODE -ne 0) { throw "Build step failed with exit code $LASTEXITCODE" } }

Remove-Item build -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory build\classes, build\stage\vscode, build\stage\icons, build\stage\docs, build\dist | Out-Null

$sources = Get-ChildItem app\src\main\java -Recurse -Filter *.java | ForEach-Object FullName
& "$jdk\javac.exe" -encoding UTF-8 --release 21 -d build\classes $sources; Check
Copy-Item app\src\main\resources\* build\classes -Recurse -Force
& "$jdk\jar.exe" --create --file build\stage\english.jar --main-class epp.Main -C build\classes .; Check
& "$jdk\jlink.exe" --add-modules java.se,jdk.compiler,jdk.zipfs,jdk.charsets --strip-debug --no-man-pages `
    --no-header-files --compress=zip-6 --output build\stage\runtime; Check

Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::Open("$PWD\build\stage\vscode\epp-language.vsix", 'Create')
$root = (Resolve-Path vscode).Path
Get-ChildItem vscode -Recurse -File -Force | ForEach-Object {
    $name = $_.FullName.Substring($root.Length + 1).Replace('\', '/')
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, $name) | Out-Null
}
$zip.Dispose()

Copy-Item icons\epp.ico build\stage\icons
Copy-Item installer\english.bat, installer\path.ps1, LICENSE.md build\stage
Copy-Item docs\LANGUAGE.md, docs\EXTENDING.md, CHANGELOG.md build\stage\docs
Copy-Item app\examples build\stage\examples -Recurse
Remove-Item build\stage\examples\errors -Recurse -Force -ErrorAction SilentlyContinue

& $makensis -V2 "-DSTAGE=$PWD\build\stage" "-DOUTFILE=$PWD\build\dist\EnglishPlusPlus-Setup.exe" installer\english.nsi; Check
Write-Host 'Built build\dist\EnglishPlusPlus-Setup.exe'
