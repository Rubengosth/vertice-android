# VÉRTICE — asistente Android local (0.2.0)

Proyecto independiente y original, diseñado para Android 13 o posterior. El objetivo es un asistente personal práctico, con estilo directo y sobrio, voz local y un núcleo extensible, no una copia del personaje ficticio.

## Primera versión
- Interfaz Android nativa de diseño propio: consola de conversación, halo de estado, micrófono y accesos a memoria e inteligencia.
- Dictado español y activación por «VÉRTICE» mediante Vosk, sin Internet. Manos libres se activa expresamente y muestra una notificación persistente; se puede detener desde la aplicación o notificación. No se graba ni conserva audio ambiental. Fuera de la aplicación solo se ejecutan consultas locales de lectura; otras tareas requieren tocar la notificación.
- Catálogo dinámico del lanzador Android, sin lista fija de nombres. Prueba «Quiero usar [nombre instalado]», «Abre [nombre]». Respeta bloqueos del sistema, perfiles y permisos. No controla arbitrariamente otras interfaces ni accede a mensajes, contactos o cuentas.
- Planificador de tareas deterministas y propuestas tipadas del modelo. Puede combinar lecturas de batería, fecha, notas, alertas y cálculo; notas y recordatorios requieren revisión. Las aperturas inferidas por el modelo también requieren revisión y nombre mencionado.
- Motor local opcional Qwen 2.5 0.5B o 1.5B con MediaPipe, descargado una vez con confirmación y hash SHA-256. Se libera después de 90 s sin tareas. No se envían conversaciones ni audio a servidores. Las herramientas básicas están disponibles sin modelo.
- Memoria SQLite privada de hasta 24 intercambios explícitos, notas y recordatorios. Se puede borrar y desactivar historial. No es una base cifrada por la aplicación. No almacenes secretos.
- Avisos de recordatorios mediante alarmas inexactas y notificaciones Android, y de batería baja con app visible. Android puede retrasar alarmas; se reschedulan al abrir la app.

## Novedades 0.2.0
- Contrato único para el modelo: responde, pide aclaración o propone herramientas tipadas a partir del contexto; nunca ejecuta código libremente. Los resultados inválidos no ejecutan cambios.
- Catálogo dinámico consultable y sugerencias ante nombres mal reconocidos, con selección explícita antes de abrir. «¿Qué aplicaciones tengo?», «¿Qué aplicación abriste?», «Vuelve a abrirla», «¿Y la batería?», «Repite eso».
- La última apertura solicitada a VÉRTICE se recuerda solo con historial habilitado. No registra el uso general del teléfono.
- Activación conversacional simplificada con descarga única confirmada; sin claves ni configuraciones manuales. El rendimiento/calidad del modelo todavía necesita validación en hardware ARM real.
- Alertas de batería con manos libres activo (desactivables), y consultas de voz en segundo plano limitadas a fecha, batería y cálculo para proteger notas y aplicaciones privadas.

## Compilar
SDK Android 35, JDK 21, Gradle 8.9:
```
bash scripts/prepare_voice.sh
gradle testDebugUnitTest assembleDebug assembleDebugAndroidTest --no-daemon
```
GitHub Actions genera la APK y ejecuta pruebas sobre reconocimiento offline (audio sintético), gramática de activación, catálogo real de lanzador (aplicación de prueba independiente), persistencia de notas y manos libres en emulador.

## Límites
Primera versión experimental. No incluye control universal de aplicaciones, visión continua, acceso remoto ni Windows. El modelo de lenguaje puede equivocarse y sus propuestas no tienen ejecución arbitraria. El consumo, latencia, voz local, descarga del LLM y uso con pantalla bloqueada deben probarse en el teléfono real antes de considerar estable.

## Dependencias y atribución
- Vosk API y modelo pequeño español (Apache 2.0): https://alphacephei.com/vosk/models.html y https://github.com/alphacep/vosk-api
- Android MediaPipe Tasks GenAI: https://github.com/google-ai-edge/mediapipe
- Qwen 2.5 variantes 0.5B/1.5B, modelos compatibles de LiteRT Community: https://huggingface.co/litert-community
- Pesos de voz se descargan durante compilación; los pesos de conversación no se incluyen en la APK.

La revisión 0.1.1 tolera ruido inicial únicamente cuando se reconoce una frase explícita «oye VÉRTICE» o «hola VÉRTICE», no ante un nombre aislado precedido de ruido.
