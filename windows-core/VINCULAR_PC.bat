@echo off
cd /d "%~dp0"
where py >nul 2>&1
if errorlevel 1 (
  echo Instala Python 3.11 o superior antes de iniciar Vertice PC.
  pause
  exit /b 1
)
py -3 -m venv .venv
if errorlevel 1 exit /b 1
.venv\Scripts\python.exe -m pip install -r requirements.txt
if errorlevel 1 (
  echo No se pudo instalar la dependencia de cifrado.
  pause
  exit /b 1
)
.venv\Scripts\python.exe vertice_pc.py
pause
