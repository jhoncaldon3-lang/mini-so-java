package minishell.parser;

import java.util.ArrayList;
import java.util.List;

/**
 * Una línea completa, por ejemplo:   dir | findstr java &
 */
public class Linea {

    /** Los comandos separados por "|". Si la lista está vacía, la línea estaba vacía. */
    public final List<Comando> comandos = new ArrayList<>();

    /** true si la línea terminó en "&" (segundo plano). */
    public boolean segundoPlano;

    public boolean estaVacia() {
        return comandos.isEmpty();
    }
}
