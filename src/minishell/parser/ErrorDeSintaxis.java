package minishell.parser;

/** Se lanza cuando la línea está mal escrita (por ejemplo "dir |" sin segundo comando). */
public class ErrorDeSintaxis extends Exception {
    public ErrorDeSintaxis(String mensaje) {
        super(mensaje);
    }
}
