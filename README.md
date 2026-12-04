# Mini-SO PowerShell

Shell de comandos escrita en Java, al estilo de PowerShell. Proyecto final de Sistemas Operativos, Universidad de la Amazonia.

## Integrantes

- (completar nombres)

## Requisitos

- Windows 10 u 11.
- JDK 21 para compilar. `MiniSO.exe` no necesita Java instalado.

## Compilar y ejecutar

| Acción | Comando |
|---|---|
| Compilar (crea `src\dist\mini-so.jar`) | `.\src\compilar.bat` |
| Ejecutar con Java | doble clic en `MiniSO.bat` |
| Crear el ejecutable | `.\empaquetar.bat` |
| Ejecutar sin Java | `instalador\MiniSO\MiniSO.exe` |

Para llevarlo a otro computador, copia la carpeta `instalador\MiniSO` completa. Cierra la shell antes de volver a compilar o empaquetar.

## Comandos

| Comando | Alias | Qué hace |
|---|---|---|
| `ls [ruta]` | `Get-ChildItem`, `dir` | lista una carpeta |
| `cd [ruta]` | `Set-Location` | cambia de carpeta |
| `pwd` | `Get-Location` | muestra la carpeta actual |
| `mkdir <carpeta>...` | `md` | crea carpetas |
| `touch <archivo>...` | `New-Item` | crea archivos vacíos |
| `rm [-r] <ruta>...` | `Remove-Item`, `del` | borra (no usa la papelera) |
| `rmdir <carpeta>` | `rd` | borra una carpeta vacía |
| `cp [-r] <origen> <destino>` | `Copy-Item`, `copy` | copia |
| `mv <origen> <destino>` | `Move-Item`, `ren` | mueve o cambia de nombre |
| `cat <archivo>...` | `Get-Content`, `type` | muestra el contenido |
| `echo <texto>` | `Write-Output` | escribe un texto |
| `ps [filtro] [-hijos]` | `Get-Process` | lista procesos |
| `kill [-9] <pid\|%n>` | `Stop-Process` | termina un proceso o trabajo |
| `jobs` | `Get-Job` | trabajos en segundo plano |
| `buscar_texto <palabra> <archivo> [hilos] [--semaforo\|--sin-mutex]` | | busca con varios hilos |
| `mem_status [-w segundos]` | | estado de la memoria |
| `help` | `Get-Help` | ayuda |
| `cls` | `Clear-Host` | borra la pantalla |
| `exit` | | cierra la shell |

Cualquier otro nombre se ejecuta como programa (`ping`, `ipconfig`, `notepad`...).

## Un ejemplo de cada requisito

| Requisito | Ejemplo |
|---|---|
| Procesos | `ping -n 3 127.0.0.1` |
| Segundo plano y concurrencia | `powershell -NoProfile -Command Start-Sleep 60 &`, luego `jobs` y `kill %1` |
| Señales | `ping -t 127.0.0.1` y Ctrl+C |
| Redirección (E/S) | `ipconfig > red.txt`, `sort < red.txt` |
| Tuberías (IPC) | `tasklist \| findstr java` |
| Sincronización | `buscar_texto amazonia grande.txt 8 \| findstr Coincidencias` (comparar con `--sin-mutex`) |
| Gestión de memoria | `mem_status -w 2` |

El archivo `grande.txt` se genera desde una PowerShell de Windows:

```powershell
1..100000 | ForEach-Object { "linea ${_}: el sistema operativo de la universidad de la amazonia" } | Set-Content -Encoding UTF8 grande.txt
```
