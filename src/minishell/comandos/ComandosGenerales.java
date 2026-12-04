package minishell.comandos;

import java.io.BufferedReader;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.util.List;

import minishell.Sesion;
import minishell.consola.Consola;

/** Comandos internos generales: cd, pwd, echo, cls, help, exit. */
public final class ComandosGenerales {

    private ComandosGenerales() { }

    /** cd [ruta]  -  cambia la carpeta actual. Sin ruta, va a la carpeta personal. */
    public static int cd(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws Exception {
        String ruta = args.size() > 1 ? args.get(1) : "~";
        Path destino = s.resolver(ruta);
        if (!Files.exists(destino)) throw new NoSuchFileException(destino.toString());
        if (!Files.isDirectory(destino)) throw new NotDirectoryException(destino.toString());
        s.setDirectorio(destino.toRealPath());      // toRealPath corrige mayúsculas y atajos
        return 0;
    }

    /** pwd  -  muestra la carpeta actual. */
    public static int pwd(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        out.println(s.getDirectorio());
        return 0;
    }

    /** echo texto...  -  escribe el texto. */
    public static int echo(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        out.println(String.join(" ", args.subList(1, args.size())));
        return 0;
    }

    /** cls  -  borra la pantalla. */
    public static int cls(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        if (out == System.out) Consola.limpiarPantalla();
        return 0;
    }

    /** exit  -  cierra la shell. */
    public static int exit(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        if (s.getTrabajos().hayActivos()) {
            out.println(Consola.amarillo("Aviso: hay trabajos en segundo plano; seguirán ejecutándose."));
        }
        s.pedirSalida();
        return 0;
    }

    /** help  -  lista de comandos. */
    public static int help(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        out.println(Consola.negrita("Mini-SO - comandos disponibles"));
        out.println();
        out.println(Consola.cian("Archivos y carpetas (modifican el computador)"));
        out.println("  ls [ruta]              Get-ChildItem, dir   lista el contenido de una carpeta");
        out.println("  cd [ruta]              Set-Location         cambia de carpeta");
        out.println("  pwd                    Get-Location         muestra la carpeta actual");
        out.println("  mkdir <carpeta>...     md                   crea carpetas");
        out.println("  touch <archivo>...     New-Item             crea archivos vacíos");
        out.println("                         New-Item -ItemType Directory <carpeta>");
        out.println("  rm [-r] <ruta>...      Remove-Item, del     borra (acepta * y ?). ¡No usa la papelera!");
        out.println("  rmdir <carpeta>        rd                   borra una carpeta vacía");
        out.println("  cp [-r] <origen> <destino>  Copy-Item, copy  copia");
        out.println("  mv <origen> <destino>  Move-Item, move, ren mueve o cambia de nombre");
        out.println("  cat <archivo>...       Get-Content, type    muestra el contenido");
        out.println("  echo <texto>           Write-Output         escribe un texto");
        out.println();
        out.println(Consola.cian("Procesos"));
        out.println("  ps [filtro] [-hijos]   Get-Process          lista los procesos del sistema");
        out.println("  kill [-9] <pid|%n>     Stop-Process         termina un proceso o un trabajo");
        out.println("  jobs                   Get-Job              trabajos en segundo plano");
        out.println("  <programa> [args]      ejecuta un programa: notepad, ping, ipconfig, explorer...");
        out.println();
        out.println(Consola.cian("Requisitos especiales"));
        out.println("  buscar_texto <palabra> <archivo> [hilos] [--semaforo | --sin-mutex]");
        out.println("  mem_status [-w segundos]   estado de la memoria (-w: en tiempo real)");
        out.println();
        out.println(Consola.cian("Operadores"));
        out.println("  cmd &          segundo plano       cmd > archivo   guarda la salida en un archivo");
        out.println("  cmd1 | cmd2    tubería             cmd >> archivo  añade al final del archivo");
        out.println("                                     cmd < archivo   lee la entrada de un archivo");
        out.println();
        out.println("  cls (Clear-Host) borra la pantalla, exit cierra la shell.");
        return 0;
    }
}
