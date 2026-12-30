# VÉRTICE — asistente Android local (0.6.0)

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

## Novedades 0.6.0
- Al abrir VÉRTICE por primera vez solicita los permisos de micrófono y notificaciones de Android. Si se conceden, inicia la espera por «Oye Vértice» automáticamente. Sigue siendo visible en la notificación y se puede detener ahí, por voz o en la consola. Si se detiene expresamente, no vuelve a activarse solo. No arranca el micrófono desde el boot ni elude límites de Android.
- Reconocimiento de comandos en una frase con pre-roll de audio breve únicamente en RAM; activa el reconocedor completo solo después de la detección de la frase de llamada.
- «Crea una carpeta con nombre Proyecto Azul» funciona sin modelo de lenguaje, también durante la sesión de voz en segundo plano con el teléfono desbloqueado. Por defecto se crea en el espacio privado **Archivos** de VÉRTICE; para que aparezca en una carpeta pública, elige una carpeta de trabajo en Archivos mediante el selector oficial de Android. Se puede listar y eliminar únicamente carpetas privadas vacías previa confirmación. No se solicita acceso global al almacenamiento.
- «Dame información de Cusco»: búsqueda pública de referencia mediante Wikipedia en español, fuente visible, progreso y manejo de fallos. Sólo se envía la consulta explícita (no audio, memoria, fotos ni archivos), con filtros conservadores para datos sensibles y temas restringidos. No es un buscador universal ni una fuente de noticias en tiempo real.
- Desde Memoria o Archivos: selecciona una foto con texto, un PDF (hasta 3 páginas) o archivo de texto, analiza en el teléfono (OCR latino ML Kit incluido), revisa el extracto y guárdalo voluntariamente. Las referencias pueden consultarse con «Busca en mi memoria proyecto», se usan como contexto local y permiten olvido individual. No analiza rostros, no inspecciona todo el dispositivo y no conserva posibles credenciales. Vídeos y comprensión visual general aún no soportados.
- Conversación local en segundo plano, si el modelo está instalado, sin leer pantallas de otras aplicaciones; el resultado queda disponible al volver a la consola, el estado de bloqueo limita las operaciones y las acciones sensibles requieren consola. El modelo de lenguaje y la voz de salida deben medirse en un teléfono físico.
- Pruebas: voz offline, activación automática, carpeta privada real, memoria de material seleccionado, OCR sintético, acciones UI, consultas de referencia con prueba en vivo independiente (puede depender de la red).

## Compilar
SDK Android 35, JDK 21, Gradle 8.9:
```
bash scripts/prepare_voice.sh
gradle testDebugUnitTest assembleDebug assembleDebugAndroidTest --no-daemon
```
GitHub Actions genera la APK y ejecuta pruebas sobre reconocimiento offline (audio sintético), gramática de activación, catálogo real de lanzador (aplicación de prueba independiente), persistencia de notas y manos libres en emulador.

## Límites
Primera versión experimental. No incluye control universal de aplicaciones, vigilancia de pantalla, visión general, borrado externo, acceso remoto ni Windows. El modelo de lenguaje puede equivocarse y sus propuestas no tienen ejecución arbitraria. El consumo, latencia, voz local, descarga del LLM y uso con pantalla bloqueada deben probarse en el teléfono real antes de considerar estable.

## Dependencias y atribución
- Vosk API y modelo pequeño español (Apache 2.0): https://alphacephei.com/vosk/models.html y https://github.com/alphacep/vosk-api
- Android MediaPipe Tasks GenAI: https://github.com/google-ai-edge/mediapipe
- Qwen 2.5 variantes 0.5B/1.5B, modelos compatibles de LiteRT Community: https://huggingface.co/litert-community
- Pesos de voz se descargan durante compilación; los pesos de conversación no se incluyen en la APK.

La revisión 0.1.1 tolera ruido inicial únicamente cuando se reconoce una frase explícita «oye VÉRTICE» o «hola VÉRTICE», no ante un nombre aislado precedido de ruido.


### Corrección 0.6.1
- La orden explícita de abrir una app se resuelve contra el catálogo del dispositivo; el modelo no puede decidir un destino diferente ni lanzar apps.
- `Vertiz abre Facebook` se normaliza como una variante de dictado de VÉRTICE.
- `Abre YouTube y busca feid`, `busca feid en YouTube` y `busca en YouTube feid` envían el término literalmente a la app oficial por enlace HTTPS, o al manejador web de Android si la app no puede resolverlo. No automatizan pulsaciones ni confirman que apareció un resultado.
- Si Android no cambia de pantalla, el asistente muestra una opción de reintentar. La apertura desde la pantalla principal requiere la notificación de la sesión cuando Android restringe las aperturas en segundo plano.
- Las órdenes directas continúan disponibles durante una consulta de IA. La espera de la respuesta se limita a 25 segundos; si el cálculo nativo tarda más, se descarta el resultado tardío (no implica que el cálculo nativo pueda cancelarse).
- Las pruebas de regresión incluyen dos apps de prueba distintas, la frase reportada y el enlace de búsqueda codificado. Probar la app real de YouTube en un Android físico queda pendiente.

### 0.6.2 — conversación y aprendizaje local
- Una operación usa un resultado tipado interno; el texto normal dice «Abriendo Contactos» o «Buscando…», sin mostrar el diagnóstico técnico de Android. Es una solicitud de apertura, no una afirmación de que otra app se abrió.
- El contexto reutiliza hasta 48 intercambios recientes, recupera coincidencias de temas anteriores y selecciona preferencias explícitas. La inferencia conserva un presupuesto acotado de contexto; no reentrena el modelo.
- Ejemplos: «Prefiero respuestas cortas», «Me interesa la astronomía», «Cuando diga bitácora, me refiero a Atlas Prueba». Los alias son voluntarios, se enlazan a una app instalada única y se revalidan antes de abrirla. Los nombres reales tienen prioridad.
- Si una orden de apertura contiene un nombre no reconocido, se pregunta cuál era; una aclaración explícita en los siguientes 45 segundos permite resolverla sin modelar una acción distinta. No se crea un alias permanente implícito.
- «¿Qué recuerdas de mí?» y Memoria → Lo que recuerda de ti muestran preferencias y alias. Se pueden olvidar individualmente o borrar junto con la conversación. Desactivar la memoria elimina esos aprendizajes. No se indexa la pantalla ni se aprenden credenciales o datos sensibles; los controles son conservadores, no un detector perfecto.
- Mantiene la separación del ejecutor directo y el modelo conversacional; los permisos del sistema siguen vigentes. No se redescarga el modelo para actualizar si se conserva el mismo paquete y la firma de 0.6.1.

### 0.7.0 — agente híbrido con ejecución comprobada
- Conserva el modelo conversacional, reconocimiento de voz y herramientas locales. Las consultas públicas usan Wikipedia en español; no requiere claves de IA en la nube ni envía la conversación o archivos al buscador.
- Planes acotados de hasta cuatro pasos: por ejemplo «Investiga la fotosíntesis y guarda un resumen en una nota» o «Busca información de Cusco y dime la batería». La nota requiere aprobación, conserva extractos breves y enlaces a las fuentes y se comprueba la escritura. Una búsqueda fallida detiene los pasos siguientes.
- «Busca más sobre eso» recupera el último tema público encontrado si la memoria está habilitada. Al borrar o desactivar memoria se olvida el tema. No reentrena el modelo.
- El modelo local también puede proponer una consulta pública explícita cuyo tema debe estar literalmente en la petición. No puede publicar, enviar archivos ni inventar herramientas.
- Desde otras apps, una orden exacta de apertura puede ofrecer una notificación que abre directamente el destino con un toque, sin pasar por el centro de control. Android conserva sus restricciones de inicio en segundo plano. No requiere accesibilidad ni superposición.
- La conexión real a Wikipedia, el rendimiento del modelo en hardware físico y la apertura desde una notificación dependen del dispositivo y requieren comprobación adicional.


### 0.8.0 — Fusión de capacidades
- **ARGOS:** enlace cifrado privado IPv4 con huella TLS, código de sesión y compañero opcional para Windows. Android puede compartir una conversación explícita con el motor Ollama de la PC; ambos ven la historia de esa sesión. Se mantienen separados los datos privados locales. No hay reenvío automático ni shell remoto.
- **OpenJarvis:** componente real de análisis de complejidad adaptado previamente por ARGOS, ahora reutilizado para ajustar el presupuesto de respuesta del compañero de PC.
- **OpenUltron:** diseño de comandos inmediatos y rutinas enseñadas, reimplementado en Java para español; no se copió la app ni su servicio de accesibilidad. «Crea rutina modo estudio: volumen 30 y luego dime la batería»; después «modo estudio». Gestiona rutinas en Ajustes. Las guardadas se validan al ejecutarse. Solo hasta cuatro operaciones registradas, una salida a otra app como último paso. No se graban gestos ni contenidos de otras apps.
- «Volumen 40», «temporizador de cinco minutos» y «alarma a las 7:30 pm»: volumen multimedia verificado por Android; para alarma/temporizador se abre la aplicación Reloj para confirmar, no se promete que el reloj haya guardado una alarma.
- «Clima en Cusco, Perú» o «resumen diario en Cusco, Perú»: ciudad explícita, Open-Meteo, sin acceder a GPS. El resumen incluye hora y estado local; no incluye noticias aún.
- Contraseñas, transacciones, pantallas ajenas, permisos especiales y control de terceros no forman parte de la fusión. No se ha incluido Pilot universal ni IA en la nube. La PC debe ejecutar Ollama y un modelo local, o seguir usando el motor de Android. La memoria PC es temporal y no se sincronizan automáticamente los chats antiguos del móvil.
- Fuentes: [OpenJarvis](https://github.com/open-jarvis/OpenJarvis), [OpenUltron](https://github.com/codeWithNitish01/OpenUltron), [Open-Meteo](https://open-meteo.com/en/docs), [Ollama](https://docs.ollama.com/api/chat). Código adaptado de ARGOS / OpenJarvis y su atribución Apache-2.0 en windows-core/OPENJARVIS_NOTICE.md y LICENSE. Las rutinas, controles y clima se implementaron de manera independiente inspirándose en el diseño de OpenUltron.
- Pendiente de validar en teléfonos físicos: latencia y recursos, síntesis y dictado, permisos y Reloj de cada fabricante, clima en vivo y Ollama real en Windows.
