$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
./build.ps1 -ReceiverPath obj/Glide.exe
./package.ps1 -ReceiverPath obj/Glide.exe
Copy-Item dist/Glide.apk dist/public/HyewonRemote.apk
Copy-Item dist/Glide.apk dist/혜원리모컨.apk
& ./obj/inno/ISCC.exe /Qp release/setup.iss
if($LASTEXITCODE){throw 'Installer compile failed'}
