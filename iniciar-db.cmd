@echo off
setlocal EnableExtensions EnableDelayedExpansion
REM ==================================================================
REM  Neon Gym - Inicia PostgreSQL 16 con Docker Compose
REM  Uso: doble clic, o desde CMD:  iniciar-db.cmd [--no-pause]
REM ==================================================================

set "CONTAINER=neongym-postgres"
set "MAX_INTENTOS=30"
set "NO_PAUSE="
if /i "%~1"=="--no-pause" set "NO_PAUSE=1"

echo.
echo ==============================================
echo   NEON GYM - Iniciando base de datos
echo ==============================================
echo.

REM 1. Verificar que Docker este instalado
where docker >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker no esta instalado o no esta en el PATH.
    echo         Instala Docker Desktop: https://www.docker.com/products/docker-desktop/
    goto :fallo
)
echo [OK] Docker instalado.

REM 2. Verificar que Docker Desktop este en ejecucion
docker info >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker Desktop no esta en ejecucion.
    echo         Abre Docker Desktop, espera a que indique "Engine running" y vuelve a ejecutar este script.
    goto :fallo
)
echo [OK] Docker Desktop en ejecucion.

REM 3. Ubicarse en el directorio del docker-compose.yml (el de este script)
cd /d "%~dp0"
if not exist "docker-compose.yml" (
    echo [ERROR] No se encontro docker-compose.yml en %~dp0
    goto :fallo
)

if not exist ".env" (
    if exist ".env.example" (
        copy /y ".env.example" ".env" >nul
        echo [AVISO] No existia .env; se creo a partir de .env.example.
        echo         Revisa y cambia la contrasena en el archivo .env.
    ) else (
        echo [ERROR] No existe el archivo .env ni .env.example.
        goto :fallo
    )
)

REM 4. Levantar el contenedor
echo.
echo Ejecutando: docker compose up -d
docker compose up -d
if errorlevel 1 (
    echo [ERROR] docker compose up -d fallo. Revisa los mensajes anteriores.
    goto :fallo
)

REM 5. Esperar a que PostgreSQL este saludable
echo.
echo Esperando a que PostgreSQL este listo
set /a INTENTO=0
:esperar
set /a INTENTO+=1
set "STATUS="
for /f "delims=" %%s in ('docker inspect --format "{{.State.Health.Status}}" %CONTAINER% 2^>nul') do set "STATUS=%%s"
if /i "!STATUS!"=="healthy" goto :listo
if !INTENTO! geq %MAX_INTENTOS% goto :timeout
<nul set /p "=."
ping -n 3 127.0.0.1 >nul
goto :esperar

:listo
echo.
echo.
echo [OK] PostgreSQL inicio correctamente (estado: healthy).
echo      Contenedor: %CONTAINER%   Puerto: 5432
echo.
echo Para detener la base de datos (los datos se conservan):
echo      detener-db.cmd
echo   o bien:
echo      docker compose down
echo.
if not defined NO_PAUSE pause
endlocal
exit /b 0

:timeout
echo.
echo [ERROR] PostgreSQL no estuvo listo a tiempo (ultimo estado: !STATUS!).
echo         Revisa los registros con:  docker compose logs postgres
goto :fallo

:fallo
echo.
if not defined NO_PAUSE pause
endlocal
exit /b 1
