# Compila l'APK firmato e lo pubblica come GitHub Release. Uso: .\release.ps1 1.2
param([Parameter(Mandatory)][string]$Version)
$ErrorActionPreference = "Stop"
if (git status --porcelain) { throw "Ci sono modifiche non committate: committa prima di rilasciare." }

.\gradlew.bat :app:assembleRelease "-PversionName=$Version"
if ($LASTEXITCODE) { throw "Build fallita" }

$apk = "app\build\outputs\apk\release\plateau-$Version.apk"
Copy-Item app\build\outputs\apk\release\app-release.apk $apk -Force
git tag "v$Version"
git push origin "v$Version"
gh release create "v$Version" $apk --title "Plateau $Version" --generate-notes
