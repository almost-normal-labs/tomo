param($Work="$env:TEMP\vozS26build17", $Key="$env:USERPROFILE\.android\lupa-local.p12")
$ErrorActionPreference='Stop'
function Invoke-BuildStep($program,[string[]]$params){
 & $program @params
 if($LASTEXITCODE){throw "$program failed"}
}
$src=$PSScriptRoot
Push-Location $Work
try {
 $java=(Resolve-Path 'zulu*\bin').Path
 $bt="$Work\android-15"
 $sdk="$Work\android-35\android.jar"
 $jars='classes.jar','jna.jar','sherpa.jar','kotlin.jar'
 $files=(Get-ChildItem "$src\src\*.java").FullName
 # Sin clases viejas de archivos que ya no existen.
 if(Test-Path classes){Remove-Item -Recurse -Force classes}
 Invoke-BuildStep "$java\javac.exe" (@('-encoding','UTF-8','-cp',"$sdk;classes.jar;jna.jar;sherpa.jar;kotlin.jar",'-d','classes')+$files)
 Invoke-BuildStep "$java\javac.exe" @('-encoding','UTF-8','-cp','classes','-d','tests',"$src\Test.java")
 Invoke-BuildStep "$java\java.exe" @('-ea','-cp','tests;classes','mx.local.lupa.Test')
 Invoke-BuildStep "$java\javac.exe" @('-encoding','UTF-8','-cp','classes;json.jar','-d','tests',"$src\DecisionTest.java")
 Invoke-BuildStep "$java\java.exe" @('-ea','-cp','tests;classes;json.jar','mx.local.lupa.DecisionTest')
 Invoke-BuildStep "$java\jar.exe" @('cf','app.jar','-C','classes','.')
 Invoke-BuildStep "$java\java.exe" (@('-cp',"$bt\lib\d8.jar",'com.android.tools.r8.D8','--min-api','34','--lib',$sdk,'--output','dex','app.jar')+$jars)
 Invoke-BuildStep "$bt\aapt2.exe" @('compile','--dir',"$src\res",'-o','res.zip')
 Invoke-BuildStep "$bt\aapt2.exe" @('link','-I',$sdk,'--manifest',"$src\AndroidManifest.xml",'-o','raw.apk','res.zip')
 # Fuentes de la identidad «Sello sereno» (OFL), compartidas con hibi y zeni.
 New-Item -ItemType Directory assets\fuentes -Force | Out-Null
 Copy-Item "$src\res\font\*.ttf","$src\fuentes\*.txt" assets\fuentes -Force
 Invoke-BuildStep "$java\jar.exe" @('uMf','raw.apk','-C','dex','classes.dex','lib','assets')
 Invoke-BuildStep "$bt\zipalign.exe" @('-f','-P','16','4','raw.apk','aligned.apk')
 if(!(Test-Path $Key)){
  [IO.Directory]::CreateDirectory((Split-Path $Key)) | Out-Null
  $env:LUPA_PASS=[guid]::NewGuid().ToString('N')
  $env:LUPA_PASS | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString | Set-Content "$Key.dpapi"
  Invoke-BuildStep "$java\keytool.exe" @('-genkeypair','-keystore',$Key,'-storepass:env','LUPA_PASS','-alias','lupa','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Lupa local')
 }else{
  $env:LUPA_PASS=[Net.NetworkCredential]::new('',((Get-Content "$Key.dpapi")|ConvertTo-SecureString)).Password
 }
 Invoke-BuildStep "$java\java.exe" @('-jar',"$bt\lib\apksigner.jar",'sign','--ks',$Key,'--ks-pass','env:LUPA_PASS','--v4-signing-enabled','false','--out',"$src\Lupa-Sico.apk",'aligned.apk')
 Invoke-BuildStep "$java\java.exe" @('-jar',"$bt\lib\apksigner.jar",'verify','--verbose',"$src\Lupa-Sico.apk")
 Invoke-BuildStep "$bt\aapt.exe" @('dump','permissions',"$src\Lupa-Sico.apk")
}finally{
 $env:LUPA_PASS=$null
 Pop-Location
}