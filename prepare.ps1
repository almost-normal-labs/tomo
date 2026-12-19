param($Work="$env:TEMP\vozS26build17")
$ErrorActionPreference='Stop'
if(Test-Path $Work){throw "Use a new working directory"}
New-Item -ItemType Directory $Work | Out-Null
Push-Location $Work
function Get-Artifact($url,$file,$hash){
 & curl.exe -fsSL --retry 2 $url -o $file
 if($LASTEXITCODE -or ($hash -and (Get-FileHash $file).Hash -ne $hash)){throw $url}
}
function Expand-Bundle($file,[string[]]$items){
 & tar.exe -xf $file @items
 if($LASTEXITCODE){throw $file}
}
try{
 foreach($url in @('https://cdn.azul.com/zulu/bin/zulu17.56.15-ca-jdk17.0.14-win_x64.zip','https://dl.google.com/android/repository/platform-35_r02.zip','https://dl.google.com/android/repository/build-tools_r35_windows.zip')){
  Get-Artifact $url sdk.zip
  Expand-Bundle sdk.zip
  Remove-Item -LiteralPath sdk.zip
 }
 Get-Artifact https://repo.maven.apache.org/maven2/com/alphacephei/vosk-android/0.3.75/vosk-android-0.3.75.aar vosk.zip AB2F8B91AC8051561AA325546B35FED9A68B36B8121BAC5C6FB927525C4ADFAD
 Get-Artifact https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar jna.zip 7F053E3EC99E14DD71259C82C1C8A02738D64A13C31226B2ACC170F3060951E0
 Get-Artifact https://jitpack.io/cz/adaptech/tesseract4android/tesseract4android/4.9.0/tesseract4android-4.9.0.aar tess.zip BCE5D6413A1A5AE3D7240033FBBC851BA3217D0A08D9769400E17A077F42CB2A
 foreach($name in 'vosk','jna','tess'){
  Expand-Bundle "$name.zip" @('classes.jar','jni/arm64-v8a')
  if($name -ne 'tess'){Rename-Item classes.jar "$name.jar"}
 }
 New-Item -ItemType Directory assets\tessdata,lib,classes,dex | Out-Null
 Move-Item -LiteralPath jni\arm64-v8a -Destination lib
 Get-Artifact https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip model.zip 09B239888F633EF2F0B4E09736E3D9936ACFD810BC65D53FAD45261762C6511F
 Expand-Bundle model.zip
 Move-Item -LiteralPath vosk-model-small-es-0.42 -Destination assets\voz
 Get-Artifact https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/spa.traineddata assets\tessdata\spa.traineddata 6F2E04D02774A18F01BED44B1111F2CD7F3BA7AC9DC4373CD3F898A40EA6B464
}finally{Pop-Location}
