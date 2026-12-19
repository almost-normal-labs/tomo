# Pruebas en Samsung Galaxy S26 Ultra

17 de diciembre de 2026. SM-S948B, Snapdragon SM8850, Android API 37, ARM64, idioma de interfaz inglés. Sico-GUI-4B Q4_0, proyector F16 en CPU. Se ejecutó el motor local por instrumentación y se comprobó la aplicación instalada. Los archivos GGUF pasaron la validación SHA-256.

## Medición del motor

Tiempos en segundos, un pase por perfil, tres imágenes sintéticas en el mismo proceso. La carga se registra aparte. Los pasos incluyen preprocesamiento del modelo y generación, sin captura Android ni revisión humana. El perfil rápido reduce la resolución a 360 × 768 en estas pruebas y pide una acción concisa. El detallado conserva 480 × 1024.

| Perfil | Carga | 73 % sin cargar | Toque en Batería | 46 % cargando | Media por paso |
|---|---:|---:|---:|---:|---:|
| Hexagon detallado | 5,18 | 24,56 | 26,16 | 29,09 | 26,60 |
| Hexagon rápido | 4,29 | 13,06 | 14,80 | 16,15 | 14,67 |
| CPU rápido | 5,15 | 37,29 | 34,82 | 34,44 | 35,52 |

Los tres perfiles interpretaron ambas lecturas correctamente en español e identificaron un punto dentro de la fila esperada. El observador nativo detectó un producto matricial en HTP0 en los seis pasos Hexagon y ninguno en CPU. No se midió qué fracción de todas las operaciones se ejecutó en la NPU. Las condiciones térmicas y de uso variaron. No es un estudio controlado de autonomía ni un pronóstico para cualquier app. Una variante previa con instrucciones más cortas falló en el formato y se descartó.

## Aplicación instalada

- La prueba sintética desde el panel dio 73 % sin cargar en 17,25 s, incluida la carga.
- En la pantalla de actividad de batería, se registraron 15,60 s. En la pantalla de ajustes de pantalla, 17,07 s y una acción de respuesta. En ambas se observó cálculo HTP0. No se verificó el contenido del cuadro protegido.
- «Abre Ajustes» y «abre batería» abrieron las pantallas correspondientes. Se comprobó la ruta de almacenamiento en Mis archivos. No se ensayó una cadena completa de gestos autónomos entre aplicaciones.
- Vosk transcribió «abre ajustes y busca batería» a partir de un WAV sintético de 16 kHz. El OCR leyó «Batería 73 %». No se grabó el micrófono ni se evaluó la voz del usuario.
- Se verificaron la firma, la instalación, la persistencia de los modelos, el permiso de micrófono, la accesibilidad y el acceso rápido. Se desinstaló el paquete de pruebas y se retiraron los archivos de transferencia. No se requiere USB para el uso diario.
