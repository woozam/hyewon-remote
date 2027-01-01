param([switch]$Init)
$ErrorActionPreference='Stop'
$path=Join-Path $env:LOCALAPPDATA 'HyewonRelease'
$secret=Join-Path $path 'updates.dpapi'
$rsa=[Security.Cryptography.RSA]::Create(3072)
if(!(Test-Path $secret)){
 if(!$Init -or (Test-Path release/update.pub)){throw 'Original release key needed'}
 New-Item -ItemType Directory -Force $path | Out-Null
 [IO.File]::WriteAllBytes($secret,[Security.Cryptography.ProtectedData]::Protect($rsa.ExportPkcs8PrivateKey(),$null,'CurrentUser'))
}
$key=[Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($secret),$null,'CurrentUser')
$read=0;$rsa.ImportPkcs8PrivateKey($key,[ref]$read)
if($Init){$rsa.ToXmlString($false) | Set-Content release/update.pub -NoNewline;return}
if($rsa.ToXmlString($false) -ne (Get-Content release/update.pub -Raw)){throw 'Key mismatch'}
$version=([xml](Get-Content android/AndroidManifest.xml -Raw)).manifest.versionName
$hash=(Get-FileHash dist/public/HyewonSetup.exe).Hash
$apk=(Get-FileHash dist/public/HyewonRemote.apk).Hash
$data="$version|$hash|$apk"
$sig=$rsa.SignData([Text.Encoding]::ASCII.GetBytes($data),[Security.Cryptography.HashAlgorithmName]::SHA256,[Security.Cryptography.RSASignaturePadding]::Pkcs1)
"$data|$([Convert]::ToBase64String($sig))" | Set-Content dist/public/update.txt -Encoding ascii
