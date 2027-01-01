param([string]$ReceiverPath='dist/Glide.exe')
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
Add-Type -AssemblyName System.IO.Compression.FileSystem
$files=[ordered]@{
 'Glide/먼저 읽기.txt'='QuickStart.ko.txt'
 'Glide/Glide.exe'=$ReceiverPath
 'Glide/host.json'='dist/host.json'
 'Glide/Chrome/manifest.json'='dist/Chrome/manifest.json'
 'Glide/Chrome/worker.js'='dist/Chrome/worker.js'
 'Glide/Android/Glide.apk'='dist/Glide.apk'
}
$stage=New-Item -ItemType Directory -Path ("obj/개인용 패키지 "+[guid]::NewGuid().ToString('N'))
$zip=Join-Path $stage.FullName 'Glide-UDP.zip'
$archive=[IO.Compression.ZipFile]::Open($zip,'Create',[Text.Encoding]::UTF8)
try {
 foreach($entry in $files.GetEnumerator()){
  [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Resolve-Path $entry.Value).Path,$entry.Key)
 }
} finally {$archive.Dispose()}
[IO.Compression.ZipFile]::ExtractToDirectory($zip,$stage.FullName)
foreach($entry in $files.GetEnumerator()){
 if((Get-FileHash (Join-Path $stage.FullName $entry.Key)).Hash -ne (Get-FileHash $entry.Value).Hash){throw $entry.Key}
}
$root=Join-Path $stage.FullName 'Glide'
$hostInfo=Get-Content -Raw "$root/host.json" | ConvertFrom-Json
$manifest=Get-Content -Raw "$root/Chrome/manifest.json" | ConvertFrom-Json
$hash=[Security.Cryptography.SHA256]::Create().ComputeHash([Convert]::FromBase64String($manifest.key))
$id=-join ($hash[0..15] | ForEach-Object {[char](97+($_ -shr 4));[char](97+($_ -band 15))})
if($hostInfo.allowed_origins[0] -ne "chrome-extension://$id/" -or $hostInfo.path -ne 'Glide.exe'){throw 'Chrome host mismatch'}
& node --check "$root/Chrome/worker.js"
if($LASTEXITCODE){throw 'Chrome worker'}
& "$env:ANDROID_HOME/build-tools/35.0.1/apksigner.bat" verify "$root/Android/Glide.apk"
if($LASTEXITCODE){throw 'APK signature'}
& "$root/Glide.exe" --test | Out-Null
if($LASTEXITCODE){throw "Receiver test $LASTEXITCODE"}
Copy-Item -LiteralPath $zip -Destination Glide-UDP.zip -Force
Get-Item Glide-UDP.zip | Select-Object Name,Length
'OK: extracted file hashes, Chrome host, worker syntax, APK signature, receiver self-test'

