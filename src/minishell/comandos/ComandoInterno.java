package minishell.comandos;

import java.io.BufferedReader;
import java.io.PrintStream;
import java.util.List;

import minishell.Sesion;

/**
 * Lo que todo comando interno sabe hacer: ejecutarse.
 *
 * @param args    las palabras del comando; args.get(0) es su nombre
 * @param sesion  el estado de la shell (carpeta actual, trabajos...)
 * @param entrada de dónde lee (un archivo con "<", una tubería, o nada)
 * @param salida  dónde escribe (la pantalla, un archivo con ">", o una tubería)
 * @return código de salida: 0 = todo bien
 */
@FunctionalInterface
public interface ComandoInterno {
    int ejecutar(List<String> args, Sesion sesion, BufferedReader entrada, PrintStream salida) throws Exception;
}
