@echo off
rem ==============================================================
rem  empaquetar.bat - Crea instalador\MiniSO\MiniSO.exe
rem  El .exe trae su propio Java: funciona en computadores sin Java.
rem ==============================================================
cd /d "%~dp0"

call src\compilar.bat sinpausa
if errorlevel 1 (
    if not "%1"=="sinpausa" pause
    exit /b 1
)
rem compilar.bat cambia a la carpeta src: volvemos a la raiz
cd /d "%~dp0"

rem Buscar jpackage.exe: en PATH, en JAVA_HOME o en el JDK instalado
set "JPACKAGE="
where jpackage >nul 2>nul
if not errorlevel 1 set "JPACKAGE=jpackage"
if not defined JPACKAGE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\jpackage.exe" set "JPACKAGE=%JAVA_HOME%\bin\jpackage.exe"
if not defined JPACKAGE for /d %%D in ("C:\Program Files\Java\jdk-*") do if exist "%%D\bin\jpackage.exe" set "JPACKAGE=%%D\bin\jpackage.exe"
if not defined JPACKAGE (
    echo *** No se encontro jpackage. Instala el JDK 21 o define JAVA_HOME. ***
    if not "%1"=="sinpausa" pause
    exit /b 1
)

if exist instalador rmdir /s /q instalador
if exist instalador (
    echo *** No se pudo borrar la carpeta instalador. Cierra MiniSO.exe e intenta de nuevo. ***
    if not "%1"=="sinpausa" pause
    exit /b 1
)

echo Creando el ejecutable (tarda un poco)...
"%JPACKAGE%" --type app-image --name MiniSO ^
    --input src\dist --main-jar mini-so.jar --main-class minishell.Main ^
    --win-console --arguments --home ^
    --add-modules java.base,java.management,jdk.management,jdk.unsupported ^
    --dest instalador
if errorlevel 1 (
    echo *** jpackage fallo. Revisa los mensajes de arriba. ***
    if not "%1"=="sinpausa" pause
    exit /b 1
)

echo.
echo Listo: instalador\MiniSO\MiniSO.exe
if not "%1"=="sinpausa" pause
