@echo off
REM Neon Gym - Ejecuta la medicion de metricas (pruebas, cobertura, tiempos de respuesta e inicio).
REM Requiere: JAVA_HOME (JDK 21), Docker Desktop en ejecucion y la base iniciada con iniciar-db.cmd.
REM Resultado: target\metricasesumen.md
REM Uso: medir-metricas.cmd [--no-pause]
REM (Para otras opciones ejecute directamente scripts\medir-metricas.ps1, ver su ayuda.)
setlocal
set "NO_PAUSE="
if /i "%~1"=="--no-pause" set "NO_PAUSE=1"
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\medir-metricas.ps1"
set "CODIGO=%ERRORLEVEL%"
if not defined NO_PAUSE pause
exit /b %CODIGO%
