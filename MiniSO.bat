@echo off
rem ==============================================================
rem  MiniSO.bat - Abre Mini-SO en su propia ventana, como cmd.
rem  Uso: doble clic.
rem ==============================================================
rem "start" abre una ventana nueva; /D indica en que carpeta empieza la shell.
rem El jar lo genera src\compilar.bat en src\dist.
start "Mini-SO" /D "%USERPROFILE%" java -jar "%~dp0src\dist\mini-so.jar"
