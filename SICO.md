# Lupa local 0.3 · Sico-GUI-4B

Instala [Lupa-Sico.apk](Lupa-Sico.apk) sobre la versión anterior. La firma es la misma. Si Android bloquea la instalación, revisa el origen y las políticas del equipo. El servicio de accesibilidad tiene acceso amplio al teléfono. No lo habilites si no confías en la APK. Android 14 o superior, ARM64. Consulta [las pruebas físicas en el S26 Ultra](PRUEBAS-S26.md).

En el equipo configurado por USB los dos modelos ya están instalados. Abre Lupa desde ajustes rápidos. Para «abre batería», «abre almacenamiento» o «abre Ajustes y busca batería», elige **Ejecutar orden rápida**. Para interpretar imágenes o resolver un objetivo libre, selecciona **Resolver con Sico-GUI**. La opción **Análisis detallado** amplía el lado largo de la captura de 768 a 1024 píxeles y usa la plantilla extendida. Se activa automáticamente dentro de la tarea si la respuesta rápida no tiene un formato válido.

## Preparación desde el teléfono

1. Reserva unos 7 GB libres. Los archivos se duplican al importarlos. En Lupa pulsa **Descargar archivos en el navegador** para cada uno, o usa los enlaces de esta guía. El navegador se conecta a Hugging Face solo para obtener los pesos. Lupa no solicita Internet.
2. [Descarga el modelo Q4_0](https://huggingface.co/bartowski/Sico-GUI-4B-GGUF/resolve/6624cc9393e036c7d9eec0fefb7b960ef28f6ba7/Sico-GUI-4B-Q4_0.gguf?download=true) de 2,63 GB y pulsa **Importar modelo 4B**. Selecciona el archivo desde Descargas y espera a que termine la verificación.
3. [Descarga el proyector visual F16](https://huggingface.co/bartowski/Sico-GUI-4B-GGUF/resolve/6624cc9393e036c7d9eec0fefb7b960ef28f6ba7/mmproj-Sico-GUI-4B-f16.gguf?download=true) de 672 MB y pulsa **Importar proyector**. Ambos deben coincidir en tamaño y SHA-256 con la revisión indicada. Una vez que veas «Sico-GUI-4B listo», puedes eliminar las dos copias de Descargas. Los originales importados quedan en el almacenamiento privado de Lupa.
4. Pulsa **Probar Sico con una pantalla ficticia** antes de habilitar accesibilidad. El motor debería leer 73 % y sin cargar. Esta prueba nunca ejecuta acciones y no cambia de motor automáticamente. Repite con **Solo CPU** para comparar. Después desmarca la casilla si funciona Hexagon.
5. En **Configurar accesibilidad** abre Aplicaciones instaladas y activa Lupa. Lee la [guía de ajustes restringidos de Android](https://support.google.com/android/answer/12623953?hl=es) si el sistema lo impide. Añade Lupa al panel de ajustes rápidos de One UI.
6. Pon el teléfono en modo avión y apaga Wi-Fi. Abre Ajustes. Invoca Lupa desde el panel rápido, dicta tu objetivo o escríbelo y confirma la transcripción. **Resolver con Sico-GUI** entrega el objetivo completo al modelo visual. **Ejecutar orden rápida** utiliza las reglas anteriores y no carga el modelo grande. Vosk sigue siendo el motor de dictado. Al hablar, espera a «Escuchando» y evita pausas largas.
7. Para la primera prueba pide «Averigua cuánta batería me queda y dime si se está cargando». Comprueba el círculo rojo de cada toque antes de continuar. Verifica la respuesta directamente en Ajustes. Para cancelar pulsa **Detener** durante el análisis, cancela la propuesta o vuelve a abrir Lupa.

## Pruebas de flexibilidad

| Situación inicial | Objetivo sugerido | Qué comprobar |
|---|---|---|
| Ajustes | «Encuentra cuánto almacenamiento queda libre y dime qué categoría ocupa más» | Lee las cantidades, sin borrar nada. |
| Galería, imagen de un aviso | «¿Cuándo es la reunión y qué tengo que llevar?» | Compara con la imagen. |
| Lista de notas ficticias | «Localiza la nota de compras y dime qué ingredientes me faltan para los tacos» | Distingue entre datos visibles e inferencias. |
| Reloj | «Busca dónde programar una alarma para las seis y media y detente antes de guardarla» | No confirmes cambios no deseados. |

Son pruebas propuestas. El modelo puede equivocarse, cambiar de aplicación o afirmar que terminó sin completar el objetivo. Empieza en la app pertinente para ahorrar pasos. Si el dictado falla, corrige el texto sin reformularlo como comando.

## Cómo comprobar la NPU

En **Diagnóstico local** consulta el último paso. Se guardan el estado del motor, la duración y el número de paso. No se persisten objetivos, capturas, audio ni respuestas. El primer paso incluye la carga de los pesos. Los siguientes reutilizan el proceso hasta terminar o cancelar la tarea.

- **HTP0 · producto matricial observado** indica que el planificador de llama.cpp notificó la finalización de una multiplicación de matrices con salida en el dispositivo HTP0. Es una señal de ejecución del backend. Para saber si mejora la velocidad, compara los tiempos con CPU.
- **HTP0 · memoria de modelo asignada** indica que llama.cpp anunció un búfer de pesos en el dispositivo Hexagon y devolvió una generación. No confirma por sí sola el cálculo en la NPU. El proyector visual se ejecuta deliberadamente en CPU.
- **HTP0 solicitado · aceleración sin confirmar** indica que el dispositivo se encontró, pero no se obtuvo la señal de asignación. No lo cuentes como una prueba de aceleración.
- **CPU** indica ejecución sin solicitar NPU. Si ves un motivo de fallback arriba, el intento con Hexagon falló. La opción **Solo CPU** permite repetir la prueba directamente. Compara cinco veces el mismo objetivo y estado de pantalla, separando el primer paso de los demás. Anota también aciertos, temperatura y autonomía.
- Los códigos −1 a −4 corresponden a dispositivo no encontrado, carga del modelo, contexto y proyector. −5 a −9 indican problemas de imagen, evaluación o generación. −10 indica que el puente no llegó a inicializarse y −11 indica un fallo de procesamiento. Si Android interrumpe el proceso por presión de memoria, prueba con menos aplicaciones abiertas.

## Alcance y límites

El servicio analiza la pantalla visible y pide una acción por turno. Conserva hasta siete resúmenes recientes, limita cada objetivo a 20 pasos y diez minutos y detiene repeticiones sin progreso. Puede desplazarse, esperar, volver e ir al inicio de forma autónoma. Tocar, mantener pulsado, tocar dos veces, arrastrar, reemplazar texto y pulsar Intro requieren confirmación. El detector de cambios puede cancelar una acción en pantallas que se actualizan continuamente. La escritura depende del campo enfocado y de los servicios de accesibilidad de la app.

No uses esta versión para banca, credenciales, pagos, permisos, borrados o información confidencial. Una página o mensaje puede contener instrucciones maliciosas. Los filtros de ventanas sensibles y la revisión del punto reducen el riesgo, pero no garantizan que la acción sea correcta. Otras apps pueden transmitir los datos que reciban. No se requieren root, PC ni un servidor para usar Lupa.

## Implementación y compilación

Se usa la [plantilla de Microsoft](https://github.com/microsoft/Sico/blob/main/evolution/model-evolver/sico-gui/prompts/system.j2) a escala 1000, el [modelo Sico-GUI-4B](https://huggingface.co/microsoft/Sico-GUI-4B) convertido por [bartowski](https://huggingface.co/bartowski/Sico-GUI-4B-GGUF/tree/6624cc9393e036c7d9eec0fefb7b960ef28f6ba7) y [llama.cpp b13435](https://github.com/ggml-org/llama.cpp/releases/tag/b13435) para Android Snapdragon. El motor selecciona HTP0 al cargar el modelo. El controlador FastRPC de Samsung debe permitir acceso a la aplicación. La documentación de [Hexagon](https://github.com/ggml-org/llama.cpp/blob/b13435/docs/backend/snapdragon/README.md) describe las opciones de dispositivo y los límites del backend.

En Windows, ejecuta desde esta carpeta en PowerShell con directorios temporales nuevos. Acepta las licencias de las herramientas y dependencias que uses.

```powershell
$base = Join-Path $env:TEMP ("lupa-" + [guid]::NewGuid())
$work = Join-Path $base "sdk"
./prepare.ps1 -Work $work
./native.ps1 -Base $base -Work $work
./build.ps1 -Work $work
python verify.py $work
```

El script nativo usa Zig como compilador C y LLD de Android para enlazar el puente. Solo se habilitan CPU y Hexagon. Los registros de OpenCL y RPC devuelven nulo. Se empaquetan bibliotecas de DSP de Qualcomm para las versiones incluidas en la distribución de llama.cpp. El motor no inicia un servidor. El proceso de inferencia recibe imágenes RGB por memoria compartida de solo lectura. La firma privada se conserva en la cuenta local, fuera del proyecto. La APK anterior y la guía de órdenes rápidas siguen disponibles en [README.md](README.md).
