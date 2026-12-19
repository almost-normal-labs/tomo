# Validación de Sico-GUI en Windows

Prueba opcional para desarrollo. La aplicación para Android no necesita este equipo. Se utilizan las bibliotecas de CPU para Windows de llama.cpp b13435, el mismo código C del puente y los mismos GGUF. No se emula el controlador Qualcomm ni se prueba el servicio de accesibilidad.

El escenario consta de dos imágenes sintéticas, generadas en memoria. La primera muestra Ajustes en español. La segunda muestra una batería al 73 % sin cargar. Se entrega al modelo la segunda pantalla desde el guion de prueba, con el resumen real del paso anterior. No hay un teléfono conectado ni un toque real. La comprobación automática valida la posición en la fila correcta y el número de la respuesta. El estado de carga y la redacción se revisan manualmente.

En la primera ejecución se obtuvo un toque en [184, 627] sobre la escala 0–1000, dentro de Batería. Después respondió en español que quedaba un 73 % y que no se estaba cargando. El tiempo por paso fue 34,83 y 40,81 segundos con cuatro hilos en CPU de Windows, excluyendo la carga. Estos resultados no son mediciones del Galaxy. La compilación final suprime los mensajes de diagnóstico nativos del proyector que imprimían el texto de entrada.

Para reproducir, sigue primero las instrucciones de compilación de [SICO.md](../SICO.md) conservando las variables de PowerShell y el directorio temporal. Coloca ambos GGUF originales con sus nombres de descarga directamente en la carpeta temporal indicada por $base. Se requiere Python 3.12 con Pillow y la fuente Segoe UI de Windows.

```powershell
$project = $PWD.Path
Push-Location $base
try {
  curl.exe -fsSL https://github.com/ggml-org/llama.cpp/releases/download/b13435/llama-b13435-bin-win-cpu-x64.zip -o win.zip
  if ((Get-FileHash win.zip).Hash -ne '370CB8D2D0C1735A5FB83EEC6D4A6916F39566B9FBB864BAEE9F0D409B47189C') { throw 'win.zip' }
  New-Item -ItemType Directory win
  tar.exe -xf win.zip -C win
  .\ziglang\zig.exe cc -target x86_64-windows-gnu -O2 -fno-stack-protector -I llama-b13435/include -c "$project\native\sico.c" -o host.obj
  python "$project\tests\host.py"
  python "$project\tests\smoke.py"
} finally { Pop-Location }
```

La prueba verifica el SHA-256 de ambos archivos antes de cargar el modelo. Los pesos y las herramientas de escritorio son temporales y no se incluyen en la APK.


La segunda ejecución con la compilación final repitió el toque y la respuesta. Tardó 34,93 y 37,43 segundos por paso y pasó las comprobaciones automáticas.
