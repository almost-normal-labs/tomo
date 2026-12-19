param([Parameter(Mandatory=$true)]$Work)
$ErrorActionPreference='Stop'
$src=$PSScriptRoot
$key="$env:USERPROFILE\.android\lupa-local.p12"
function Invoke-TestStep($exe,[string[]]$options){
 & $exe @options
 if($LASTEXITCODE){throw $exe}
}
Push-Location $Work
try{
 $j=(Resolve-Path 'zulu*\bin').Path
 $b="$Work\android-15"
 $sdk="$Work\android-35\android.jar"
 [IO.Directory]::CreateDirectory("$Work\testdex") | Out-Null
 Invoke-TestStep "$j\javac.exe" @('-encoding','UTF-8','-cp',"$sdk;classes;jna.jar;vosk.jar",'-d','device',"$src\DeviceTest.java")
 Invoke-TestStep "$j\java.exe" @('-cp',"$b\lib\d8.jar",'com.android.tools.r8.D8','--min-api','34','--lib',$sdk,'--output','testdex','device\mx\local\lupa\DeviceTest.class')
 Invoke-TestStep "$b\aapt2.exe" @('link','-I',$sdk,'--manifest',"$src\Device.xml",'-o','test0.apk')
 Invoke-TestStep "$j\jar.exe" @('uMf','test0.apk','-C','testdex','classes.dex')
 Invoke-TestStep "$b\zipalign.exe" @('-f','4','test0.apk','test1.apk')
 $env:LUPA_PASS=[Net.NetworkCredential]::new('',((Get-Content "$Key.dpapi")|ConvertTo-SecureString)).Password
 Invoke-TestStep "$j\java.exe" @('-jar',"$b\lib\apksigner.jar",'sign','--ks',$Key,'--ks-pass','env:LUPA_PASS','--out','device.apk','test1.apk')
 Invoke-TestStep 'adb.exe' @('install','-r','device.apk')
}finally{
 $env:LUPA_PASS=$null
 Pop-Location
}
