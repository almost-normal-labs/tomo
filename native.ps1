param($Base="$env:TEMP\lupahtp26",$Work="$env:TEMP\vozS26build17")
$ErrorActionPreference="Stop"
$src=$PSScriptRoot
[IO.Directory]::CreateDirectory($Base) | Out-Null
Push-Location $Base
function Get-Package($url,$file,$sha,$target){
 if(!(Test-Path $file)){& curl.exe -fsSL --retry 2 $url -o $file}
 if((Get-FileHash $file).Hash -ne $sha){throw $file}
 if(!(Test-Path $target)){
  & tar.exe -xf $file
  if($LASTEXITCODE){throw $file}
 }
}
function Invoke-Native($exe,[string[]]$options){
 & $exe @options
 if($LASTEXITCODE){throw $exe}
}
$oldCache=$env:ZIG_GLOBAL_CACHE_DIR
try{
 Get-Package https://github.com/ggml-org/llama.cpp/releases/download/b13435/llama-b13435-bin-android-arm64-snapdragon.tar.gz snap.tgz F5F358EB84D00B84C31220E23370790CBE13D945A620CDA168A1B8C348F2950F llama-b13435
 Get-Package https://files.pythonhosted.org/packages/9d/53/b15661c6f4442c0e1ec1223c17f7a47e5cc108cb171bbdadbc675479582d/ziglang-0.14.1-py3-none-win_amd64.whl wheel.zip e4f7e089a44d5ce34181853a90cdb8456e63c6640f5d44b844a117055326c375 ziglang
 $env:ZIG_GLOBAL_CACHE_DIR="$Base\cache"
 $out="$Work\lib\arm64-v8a"
 $ld="$Work\android-15\lld-bin\lld.exe"
 $flags=@('-flavor','gnu','-m','aarch64linux','-shared','-z','max-page-size=16384')
 foreach($name in 'sico'){
  Invoke-Native .\ziglang\zig.exe @('cc','-target','aarch64-linux-musl','-fPIC','-O3','-fno-builtin-bcmp','-fno-stack-protector','-I','llama-b13435/include','-c',"$src\native\$name.c",'-o',"$name.o")
 }
 foreach($name in 'rpc','opencl'){
  Invoke-Native .\ziglang\zig.exe @('cc','-target','aarch64-linux-musl','-fPIC','-O2',"-DREGISTRY=ggml_backend_${name}_reg",'-c',"$src\native\disabled.c",'-o','disabled.o')
  $file="libggml-$name.so"
  Invoke-Native $ld ($flags+@('-soname',"libggml-$name.so",'-o',"$out\$file",'disabled.o'))
 }
 Invoke-Native $ld ($flags+@('-soname','liblupa.so','-o',"$out\liblupa.so",'sico.o','-Lllama-b13435/lib','-lmtmd','-lllama','-lggml','-lggml-base'))
 foreach($name in 'ggml','ggml-base','ggml-cpu','ggml-hexagon','llama','mtmd'){
  Copy-Item "llama-b13435\lib\lib$name.so" $out
 }
 Copy-Item 'llama-b13435\lib\libggml-htp-v*.so' $out
 Copy-Item "$src\native\assets\*" "$Work\assets"
 if(!(Test-Path json.jar)){& curl.exe -fsSL https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar -o json.jar}
 if((Get-FileHash json.jar).Hash -ne '3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796'){throw 'json'}
 Copy-Item json.jar "$Work\json.jar"
}finally{
 $env:ZIG_GLOBAL_CACHE_DIR=$oldCache
 Pop-Location
}