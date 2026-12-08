@echo off
setlocal EnableExtensions
REM ==================================================================
REM  Neon Gym - Detiene PostgreSQL SIN borrar los datos persistidos
REM  Uso: doble clic, o desde CMD:  detener-db.cmd [--no-pause]
REM ==================================================================

set "NO_PAUSE="
if /i "%~1"=="--no-pause" set "NO_PAUSE=1"

echo.
echo ==============================================
echo   NEON GYM - Deteniendo base de datos
echo ==============================================
echo.

where docker >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker no esta instalado o no esta en el PATH.
    goto :fallo
)

docker info >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker Desktop no esta en ejecucion; no hay contenedores que detener.
    goto :fallo
)

cd /d "%~dp0"

REM Sin la opcion -v: el volumen neongym-pgdata (y sus datos) se conserva.
docker compose down
if errorlevel 1 (
    echo [ERROR] No se pudo detener la base de datos.
    goto :fallo
)

echo.
echo [OK] Base de datos detenida. Los datos se conservan en el volumen "neongym-pgdata".
echo      Para iniciarla de nuevo: iniciar-db.cmd
echo.
echo      (Solo si necesitas BORRAR todos los datos: docker compose down -v)
echo.
if not defined NO_PAUSE pause
endlocal
exit /b 0

:fallo
echo.
if not defined NO_PAUSE pause
endlocal
exit /b 1
