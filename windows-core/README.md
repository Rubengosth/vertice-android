# VÉRTICE PC 0.8 — compañero opcional
Windows y Android conservan una conversación de sesión compartida **solo** al conversar explícitamente con la PC. No comparte automáticamente el historial local del teléfono.
- Python 3.11+ y Ollama con un modelo local (por defecto qwen2.5:3b; selecciona otro instalado con `--model`). Consulta la documentación oficial de Ollama.
- Abrir VINCULAR_PC.bat desde la carpeta extraída. La consola muestra un código temporal; en VÉRTICE → Ajustes → Vincular PC, pégalo. Los dos dispositivos deben estar en la misma red privada. El código contiene la huella del certificado y un secreto de sesión.
- Desde Android: «Pregunta a mi PC: explícame la fotosíntesis». En PC: escribir directamente en la consola. «Historial de la PC» consulta solo lo enviado explícitamente al compañero; /historial muestra la misma sesión.
- Si la PC está apagada, VÉRTICE conserva sus funciones locales. No se envía contenido a la nube, ni archivos, contraseñas, pantallas, audio o historial Android. No gestiona procesos, shell ni apps del PC en remoto. El vínculo y el historial PC viven en RAM; al reiniciar la consola se genera nueva clave y se olvida el historial.
- Solo TLS con huella verificada y red privada. Nunca expongas el puerto a Internet. Cierra la consola para revocar el vínculo.
