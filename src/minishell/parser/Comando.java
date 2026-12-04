package minishell.parser;

import java.util.ArrayList;
import java.util.List;

/**
 * Un comando simple, por ejemplo:   findstr java < lista.txt > resultado.txt
 */
public class Comando {

    /** Las palabras del comando: ["findstr", "java"]. La primera es el nombre. */
    public final List<String> args = new ArrayList<>();

    /** Archivo después de "<" (null si no hay). */
    public String entrada;

    /** Archivo después de ">" o ">>" (null si no hay). */
    public String salida;

    /** true si fue ">>" (agregar al final), false si fue ">" (sobrescribir). */
    public boolean anexar;

    public String nombre() {
        return args.get(0);
    }
}
