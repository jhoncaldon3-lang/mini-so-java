package minishell.parser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parser (analizador): convierte el texto que escribe el usuario en una Linea.
 *
 * Trabaja en dos fases:
 *   1. tokenizar(): corta el texto en "tokens" (palabras y símbolos).
 *        dir|findstr "mi archivo" > a.txt   ->   [dir] [|] [findstr] [mi archivo] [>] [a.txt]
 *   2. parsear(): recorre los tokens y llena la Linea con sus Comandos.
 */
public final class Parser {

    private Parser() { }

    /** Un token: su texto y si es un símbolo especial (| < > >> &) o una palabra normal. */
    private static class Token {
        final String texto;
        final boolean simbolo;

        Token(String texto, boolean simbolo) {
            this.texto = texto;
            this.simbolo = simbolo;
        }

        boolean es(String s) {
            return simbolo && texto.equals(s);
        }
    }

    // ---------------------------------------------------------------- fase 1

    private static List<Token> tokenizar(String s) throws ErrorDeSintaxis {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);

            if (Character.isWhitespace(c)) { i++; continue; }            // saltar espacios

            if (c == '|' || c == '<' || c == '&') {
                tokens.add(new Token(String.valueOf(c), true));
                i++;
            } else if (c == '>') {
                if (i + 1 < s.length() && s.charAt(i + 1) == '>') {       // ">>"
                    tokens.add(new Token(">>", true));
                    i += 2;
                } else {
                    tokens.add(new Token(">", true));
                    i++;
                }
            } else {
                // Una palabra: termina en un espacio o en un símbolo especial.
                // Lo que va entre comillas (dobles o simples) se copia tal cual, con espacios.
                StringBuilder palabra = new StringBuilder();
                while (i < s.length()) {
                    c = s.charAt(i);
                    if (Character.isWhitespace(c) || "|<>&".indexOf(c) >= 0) break;
                    if (c == '"' || c == '\'') {
                        int cierre = s.indexOf(c, i + 1);
                        if (cierre < 0) throw new ErrorDeSintaxis("Falta cerrar las comillas " + c);
                        palabra.append(s, i + 1, cierre);
                        i = cierre + 1;
                    } else {
                        palabra.append(c);
                        i++;
                    }
                }
                tokens.add(new Token(palabra.toString(), false));
            }
        }
        return tokens;
    }

    // ---------------------------------------------------------------- fase 2

    public static Linea parsear(String texto) throws ErrorDeSintaxis {
        List<Token> tok = tokenizar(texto);
        Linea linea = new Linea();
        if (tok.isEmpty()) return linea;                                 // línea vacía

        Comando cmd = new Comando();
        linea.comandos.add(cmd);

        for (int i = 0; i < tok.size(); i++) {
            Token t = tok.get(i);

            if (t.es("|")) {
                if (cmd.args.isEmpty()) throw new ErrorDeSintaxis("Falta un comando antes de '|'.");
                cmd = new Comando();                                     // empieza el siguiente
                linea.comandos.add(cmd);

            } else if (t.es("<") || t.es(">") || t.es(">>")) {
                if (i + 1 >= tok.size() || tok.get(i + 1).simbolo) {
                    throw new ErrorDeSintaxis("Falta el nombre del archivo después de '" + t.texto + "'.");
                }
                String archivo = tok.get(i + 1).texto;
                if (t.es("<")) {
                    cmd.entrada = archivo;
                } else {
                    cmd.salida = archivo;
                    cmd.anexar = t.es(">>");
                }
                i++;                                                     // ya usamos ese token

            } else if (t.es("&")) {
                if (i != tok.size() - 1) throw new ErrorDeSintaxis("'&' solo puede ir al final de la línea.");
                linea.segundoPlano = true;

            } else {
                cmd.args.add(t.texto);                                   // palabra normal
            }
        }

        if (cmd.args.isEmpty()) throw new ErrorDeSintaxis("Falta un comando al final de la línea.");

        // En una tubería, "<" solo tiene sentido en el primer comando y ">" en el último.
        int n = linea.comandos.size();
        for (int k = 0; k < n; k++) {
            Comando c = linea.comandos.get(k);
            if (c.entrada != null && k > 0)
                throw new ErrorDeSintaxis("'<' solo puede usarse en el primer comando de una tubería.");
            if (c.salida != null && k < n - 1)
                throw new ErrorDeSintaxis("'>' solo puede usarse en el último comando de una tubería.");
            traducirAlias(c);
        }
        return linea;
    }

    // ---------------------------------------------------------------- alias

    /** Nombres de PowerShell y de cmd  ->  nombre del comando interno de Mini-SO. */
    private static final Map<String, String> ALIAS = new HashMap<>();

    private static void alias(String destino, String... nombres) {
        for (String n : nombres) ALIAS.put(n.toLowerCase(Locale.ROOT), destino);
    }

    static {
        alias("ls",    "Get-ChildItem", "gci", "dir");
        alias("pwd",   "Get-Location", "gl");
        alias("cd",    "Set-Location", "sl", "chdir");
        alias("mkdir", "md");
        alias("touch", "New-Item", "ni");
        alias("rm",    "Remove-Item", "ri", "del", "erase");
        alias("rmdir", "rd");
        alias("cp",    "Copy-Item", "cpi", "copy");
        alias("mv",    "Move-Item", "mi", "move", "Rename-Item", "rni", "ren");
        alias("cat",   "Get-Content", "gc", "type");
        alias("echo",  "Write-Output", "write");
        alias("cls",   "Clear-Host", "clear");
        alias("help",  "Get-Help");
        alias("jobs",  "Get-Job");
        alias("kill",  "Stop-Process", "spps");
        alias("ps",    "Get-Process", "gps");
    }

    /** Cambia el nombre del comando si es un alias. No importan mayúsculas ni minúsculas. */
    private static void traducirAlias(Comando c) {
        String real = ALIAS.get(c.nombre().toLowerCase(Locale.ROOT));
        if (real != null) c.args.set(0, real);
    }
}
