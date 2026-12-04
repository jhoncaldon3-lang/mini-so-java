@echo off
rem ==============================================================
rem  compilar.bat - Compila Mini-SO y crea dist\mini-so.jar
rem  Uso: doble clic, o escribir  .\compilar.bat  en una terminal.
rem ==============================================================
cd /d "%~dp0"

if exist out rmdir /s /q out
echo Compilando...
rem -sourcepath . (carpeta src): javac encuentra solo todas las clases que usa Main.java
javac -encoding UTF-8 -d out -sourcepath . minishell\Main.java
if errorlevel 1 (
    echo.
    echo *** Hubo errores de compilacion. Revisa los mensajes de arriba. ***
    if not "%1"=="sinpausa" pause
    exit /b 1
)

rem Buscar jar.exe: en PATH, en JAVA_HOME o en el JDK instalado
set "JAR=jar"
where jar >nul 2>nul
if errorlevel 1 (
    if defined JAVA_HOME if exist "%JAVA_HOME%\bin\jar.exe" set "JAR=%JAVA_HOME%\bin\jar.exe"
)
if "%JAR%"=="jar" (
    where jar >nul 2>nul
    if errorlevel 1 for /d %%D in ("C:\Program Files\Java\jdk-*") do if exist "%%D\bin\jar.exe" set "JAR=%%D\bin\jar.exe"
)

if not exist dist mkdir dist
"%JAR%" --create --file dist\mini-so.jar --main-class minishell.Main -C out .
if errorlevel 1 (
    echo.
    echo *** No se pudo crear el jar. Agrega la carpeta bin del JDK al PATH o define JAVA_HOME. ***
    if not "%1"=="sinpausa" pause
    exit /b 1
)
echo.
echo Listo: dist\mini-so.jar
if not "%1"=="sinpausa" pause
