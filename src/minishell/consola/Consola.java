package minishell.consola;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;

/**
 * Consola: todo lo relacionado con la ventana de texto.
 *  - colores al estilo PowerShell (códigos ANSI)
 *  - lectura de lo que escribe el usuario
 *  - manejo de Ctrl+C (señal de interrupción)
 *  - formato de los mensajes de error
 */
public final class Consola {

    /** true si estamos en Windows. */
    public static final boolean ES_WINDOWS =
            System.getProperty("os.name").toLowerCase().startsWith("windows");

    /** Codificación de la ventana (en Windows suele ser cp850). La usan la consola y las tuberías. */
    public static final Charset CHARSET = Charset.forName(
            System.getProperty("stdout.encoding", Charset.defaultCharset().name()));

    // Códigos ANSI: secuencias invisibles que la ventana interpreta como "cambia de color".
    private static final String ROJO = "\033[91m";
    private static final String VERDE = "\033[92m";
    private static final String AMARILLO = "\033[93m";
    private static final String CIAN = "\033[96m";
    private static final String NEGRITA = "\033[1m";
    private static final String NORMAL = "\033[0m";

    private static boolean colores = false;

    // "volatile": estas variables las modifica el hilo que atiende Ctrl+C y las lee
    // el hilo principal; volatile garantiza que cada hilo vea siempre el valor más reciente.
    private static volatile boolean interrumpido = false;
    private static volatile boolean comandoEnCurso = false;
    private static volatile String promptActual = "PS> ";
    private static volatile long finDelUltimoComando = 0;     // en nanosegundos

    private static BufferedReader lector;

    private Consola() { }   // clase de utilidades: no se crean objetos de ella

    /** Se llama una sola vez al arrancar la shell. */
    public static void preparar(boolean usarColores) {
        // Solo hay colores si la salida es una ventana de verdad (no un archivo ni una tubería).
        if (usarColores && System.console() != null) activarColores();
        instalarManejadorCtrlC();
        lector = nuevoLector();
    }

    // ------------------------------------------------------------------ colores

    private static void activarColores() {
        if (ES_WINDOWS) {
            // Truco conocido: al ejecutar cmd.exe una vez, este activa en la ventana el modo
            // "terminal virtual" (que entiende colores ANSI) y lo deja activado.
            try {
                new ProcessBuilder("cmd", "/c", "").inheritIO().start().waitFor();
            } catch (Exception e) {
                return;     // si falla, seguimos sin colores
            }
        }
        colores = true;
    }

    private static String pintar(String codigo, String texto) {
        return colores ? codigo + texto + NORMAL : texto;
    }

    public static String rojo(String t)     { return pintar(ROJO, t); }
    public static String verde(String t)    { return pintar(VERDE, t); }
    public static String amarillo(String t) { return pintar(AMARILLO, t); }
    public static String cian(String t)     { return pintar(CIAN, t); }
    public static String negrita(String t)  { return pintar(NEGRITA, t); }

    public static boolean hayColores() { return colores; }

    /** Muestra un error en rojo con el formato de PowerShell:  nombre : mensaje */
    public static void error(String nombre, String mensaje) {
        System.err.println(rojo(nombre + " : " + mensaje));
    }

    /** Borra la pantalla. */
    public static void limpiarPantalla() {
        if (colores) {
            System.out.print("\033[H\033[2J");      // ANSI: cursor arriba y borrar
            System.out.flush();
        } else if (ES_WINDOWS) {
            try {
                new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
            } catch (Exception e) { /* sin borrar */ }
        }
    }

    // ------------------------------------------------------------------ Ctrl+C

    /**
     * Al pulsar Ctrl+C, el sistema operativo envía una señal de interrupción (SIGINT en Linux,
     * CTRL_C_EVENT en Windows) a TODOS los programas de la ventana: a la shell y al programa
     * que esté corriendo. El programa hijo muere; la shell, gracias a este manejador, no.
     */
    private static void instalarManejadorCtrlC() {
        try {
            sun.misc.Signal.handle(new sun.misc.Signal("INT"), senal -> {
                interrumpido = true;
                // Si un comando acaba de terminar (por este mismo Ctrl+C), el prompt
                // ya se va a mostrar: no lo repetimos.
                boolean recienTermino = System.nanoTime() - finDelUltimoComando < 500_000_000L;
                if (!comandoEnCurso && !recienTermino) {
                    // Estábamos esperando que el usuario escriba: nueva línea y prompt otra vez
                    System.out.print(System.lineSeparator() + promptActual);
                    System.out.flush();
                }
            });
        } catch (Throwable t) {
            // Si esta máquina virtual de Java no lo permite, Ctrl+C cerrará la shell.
        }
    }

    public static boolean fueInterrumpido()        { return interrumpido; }
    public static void limpiarInterrupcion()       { interrumpido = false; }
    public static void setComandoEnCurso(boolean v) {
        if (!v) finDelUltimoComando = System.nanoTime();
        comandoEnCurso = v;
    }

    // ------------------------------------------------------------------ lectura

    private static BufferedReader nuevoLector() {
        return new BufferedReader(new InputStreamReader(System.in, CHARSET));
    }

    public static void mostrarPrompt(String prompt) {
        promptActual = prompt;
        System.out.print(prompt);
        System.out.flush();
    }

    /**
     * Lee una línea. Devuelve null si el usuario cerró la entrada (Ctrl+Z y Enter en
     * Windows, Ctrl+D en Linux).
     */
    public static String leerLinea() throws InterruptedException {
        while (true) {
            interrumpido = false;
            String linea;
            try {
                linea = lector.readLine();
            } catch (java.io.IOException e) {
                linea = null;
            }
            if (linea != null) return linea;

            // En Windows, un Ctrl+C también corta la lectura y parece "fin de la entrada".
            // Esperamos un instante para que el manejador de Ctrl+C marque la interrupción
            // y, si fue eso, seguimos leyendo en vez de cerrar la shell.
            Thread.sleep(200);
            if (interrumpido) {
                lector = nuevoLector();
                continue;
            }
            return null;
        }
    }
}
