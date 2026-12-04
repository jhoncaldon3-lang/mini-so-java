package minishell;

import minishell.consola.Consola;
import minishell.ejecucion.Ejecutor;
import minishell.parser.ErrorDeSintaxis;
import minishell.parser.Linea;
import minishell.parser.Parser;

/**
 * Punto de entrada de Mini-SO.
 *
 * El corazón de toda shell es un bucle llamado REPL:
 *   Read (leer la orden) -> Eval (interpretarla y ejecutarla) -> Print (mostrar) -> Loop (repetir)
 */
public class Main {

    public static void main(String[] argumentos) throws Exception {
        boolean usarColores = true;
        boolean empezarEnCasa = false;
        for (String a : argumentos) {
            if (a.equals("--sin-colores")) usarColores = false;
            if (a.equals("--home")) empezarEnCasa = true;       // empezar en la carpeta del usuario
        }

        Consola.preparar(usarColores);
        Sesion sesion = new Sesion();
        if (empezarEnCasa) sesion.setDirectorio(sesion.resolver("~"));
        Ejecutor ejecutor = new Ejecutor(sesion);

        mostrarBienvenida();

        while (!sesion.debeSalir()) {
            sesion.getTrabajos().revisar();            // ¿terminó algún trabajo de fondo?

            Consola.mostrarPrompt("PS " + sesion.getDirectorio() + "> ");
            String texto = Consola.leerLinea();        // READ
            if (texto == null) {                       // fin de la entrada
                System.out.println();
                break;
            }

            Linea linea;
            try {
                linea = Parser.parsear(texto);         // EVAL, parte 1: entender
            } catch (ErrorDeSintaxis e) {
                Consola.error("Parser", e.getMessage());
                continue;
            }
            if (linea.estaVacia()) continue;

            ejecutor.ejecutar(linea, texto.trim());    // EVAL, parte 2: ejecutar
        }

        System.out.println("Hasta pronto.");
        System.exit(0);
    }

    private static void mostrarBienvenida() {
        System.out.println(Consola.negrita("Mini-SO PowerShell") + " (Java " + System.getProperty("java.version") + ")");
        System.out.println("Proyecto final de Sistemas Operativos - Universidad de la Amazonia.");
        System.out.println();
        System.out.println("Escribe 'Get-Help' o 'help' para ver los comandos disponibles.");
        System.out.println();
    }
}
