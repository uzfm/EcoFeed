param([string]$OpenPnP = "$env:ProgramFiles\openpnp")
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$build = Join-Path $root 'build'
New-Item -ItemType Directory -Force -Path $build | Out-Null
$source = @(Get-ChildItem (Join-Path $root 'app') -Filter '*.java' | ForEach-Object FullName)
& javac --release 23 -encoding UTF-8 -cp "$OpenPnP\*;$OpenPnP\lib\*" -d $build $source
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$translations = Join-Path $build 'org\openpnp'
New-Item -ItemType Directory -Force -Path $translations | Out-Null
Copy-Item (Join-Path $root 'app\translations_uk.properties') (Join-Path $translations 'translations_uk.properties') -Force
& jar --create --file (Join-Path $root 'app\EcoFeed.jar') -C $build .
exit $LASTEXITCODE
