package minishell.ejecucion;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.Reader;
import java.nio.channels.Channels;
import java.nio.channels.Pipe;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import minishell.Sesion;
import minishell.comandos.ComandosInternos;
import minishell.consola.Consola;
import minishell.parser.Comando;
import minishell.parser.Linea;

/**
 * Ejecutor: lleva a cabo una Linea ya analizada.
 *
 *  - Comandos internos: los ejecuta la propia shell (en un hilo si van en tubería o en fondo).
 *  - Programas externos: crea un PROCESO HIJO con ProcessBuilder.start(), que por dentro hace
 *    la llamada al sistema que crea procesos (Linux: fork + exec; Windows: CreateProcess).
 *  - Redirecciones (< > >>): conecta la entrada o la salida del hijo a un archivo.
 *  - Tuberías (|): conecta la salida de un proceso con la entrada del siguiente.
 *  - Segundo plano (&): no espera al hijo; lo registra como trabajo.
 */
public class Ejecutor {

    /** Código de salida de un programa de Windows terminado con Ctrl+C (0xC000013A). */
    private static final int CTRL_C_WINDOWS = 0xC000013A;

    /** Archivo "nulo": entrada vacía para los trabajos de fondo (para que no roben el teclado). */
    private static final File NULO = new File(Consola.ES_WINDOWS ? "NUL" : "/dev/null");

    private final Sesion sesion;

    public Ejecutor(Sesion sesion) {
        this.sesion = sesion;
    }

    public void ejecutar(Linea linea, String texto) {
        List<Comando> cmds = linea.comandos;

        // Caso 1: un solo comando interno en primer plano -> lo ejecuta la shell directamente.
        // (cd y exit DEBEN ejecutarse aquí: cambian el estado de la propia shell.)
        if (cmds.size() == 1 && !linea.segundoPlano && ComandosInternos.existe(cmds.get(0).nombre())) {
            ejecutarInternoEnPrimerPlano(cmds.get(0));
            return;
        }

        // Caso 2: programas externos y/o tuberías, en primer o segundo plano.
        ejecutarTuberia(linea, texto);
    }

    // ================================================================= internos

    private void ejecutarInternoEnPrimerPlano(Comando cmd) {
        BufferedReader entrada;
        PrintStream salida;
        try {
            entrada = abrirEntradaInterno(cmd, null);
            salida = cmd.salida != null ? abrirSalidaInterno(cmd) : System.out;
        } catch (IOException e) {
            Consola.error("Redirección", e.getMessage());
            return;
        }
        Consola.limpiarInterrupcion();
        Consola.setComandoEnCurso(true);
        try {
            ejecutarInterno(cmd, entrada, salida);
        } finally {
            Consola.setComandoEnCurso(false);
            cerrarSinError(entrada);
            if (salida != System.out) salida.close();
        }
    }

    /** Ejecuta un comando interno y muestra sus errores en rojo. Devuelve su código de salida. */
    private int ejecutarInterno(Comando cmd, BufferedReader entrada, PrintStream salida) {
        try {
            return ComandosInternos.buscar(cmd.nombre()).ejecutar(cmd.args, sesion, entrada, salida);
        } catch (Exception e) {
            Consola.error(cmd.nombre(), ComandosInternos.describirError(e));
            return 1;
        } finally {
            salida.flush();
        }
    }

    /** Entrada de un interno: archivo con "<", la tubería anterior, o nada. */
    private BufferedReader abrirEntradaInterno(Comando cmd, InputStream anterior) throws IOException {
        if (cmd.entrada != null) {
            File f = sesion.resolver(cmd.entrada).toFile();
            try {
                return new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IOException("No se puede leer '" + f + "': " + motivo(e));
            }
        }
        if (anterior != null) return new BufferedReader(new InputStreamReader(anterior, Consola.CHARSET));
        return new BufferedReader(Reader.nullReader());
    }

    /** Salida de un interno a un archivo (">" sobrescribe, ">>" agrega). Los archivos se guardan en UTF-8. */
    private PrintStream abrirSalidaInterno(Comando cmd) throws IOException {
        File f = sesion.resolver(cmd.salida).toFile();
        try {
            return new PrintStream(new FileOutputStream(f, cmd.anexar), true, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IOException("No se puede escribir en '" + f + "': " + motivo(e));
        }
    }

    // ================================================================= tuberías

    private void ejecutarTuberia(Linea linea, String texto) {
        List<Comando> cmds = linea.comandos;
        int n = cmds.size();
        boolean fondo = linea.segundoPlano;

        List<Process> procesos = new ArrayList<>();   // procesos hijos creados
        List<Thread> hilos = new ArrayList<>();       // hilos de los comandos internos
        InputStream anterior = null;                  // lo que produce la etapa anterior

        try {
            int i = 0;
            while (i < n) {
                Comando c = cmds.get(i);
                boolean ultimo = (i == n - 1);

                if (ComandosInternos.existe(c.nombre())) {
                    // ---------- Etapa interna: corre en un hilo de la shell ----------
                    BufferedReader entrada = abrirEntradaInterno(c, anterior);
                    PrintStream salida;
                    InputStream siguiente = null;
                    if (c.salida != null) {
                        salida = abrirSalidaInterno(c);
                    } else if (ultimo) {
                        salida = System.out;
                    } else {
                        // Tubería: lo que el hilo escribe en un extremo (sink), lo lee la etapa
                        // siguiente por el otro (source). Pipe.open() pide la tubería al sistema.
                        Pipe tubo = Pipe.open();
                        salida = new PrintStream(Channels.newOutputStream(tubo.sink()), true, Consola.CHARSET);
                        siguiente = Channels.newInputStream(tubo.source());
                    }
                    final PrintStream out = salida;
                    Thread hilo = new Thread(() -> {
                        try {
                            ejecutarInterno(c, entrada, out);
                        } finally {
                            if (out != System.out) out.close();     // cerrar = avisar "fin de datos"
                            cerrarSinError(entrada);
                        }
                    }, "interno-" + c.nombre());
                    hilo.setDaemon(true);
                    hilos.add(hilo);
                    hilo.start();
                    anterior = siguiente;
                    i++;

                } else {
                    // ---------- Etapa externa: uno o varios programas seguidos ----------
                    int j = i;
                    while (j < n && !ComandosInternos.existe(cmds.get(j).nombre())) j++;

                    List<ProcessBuilder> grupo = new ArrayList<>();
                    for (int k = i; k < j; k++) {
                        Comando ck = cmds.get(k);
                        ProcessBuilder pb = new ProcessBuilder(argumentosPrograma(ck));
                        pb.directory(sesion.getDirectorio().toFile());      // carpeta actual de la shell
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);  // errores: a la ventana

                        if (k == i) {                                       // entrada del primero
                            if (ck.entrada != null) pb.redirectInput(sesion.resolver(ck.entrada).toFile());
                            else if (anterior != null) pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                            else if (fondo) pb.redirectInput(NULO);
                            else pb.redirectInput(ProcessBuilder.Redirect.INHERIT);   // el teclado
                        }
                        if (k == j - 1) {                                   // salida del último
                            if (ck.salida != null) {
                                File f = sesion.resolver(ck.salida).toFile();
                                pb.redirectOutput(ck.anexar ? ProcessBuilder.Redirect.appendTo(f)
                                                            : ProcessBuilder.Redirect.to(f));
                            } else if (k == n - 1) {
                                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);   // la ventana
                            } else {
                                pb.redirectOutput(ProcessBuilder.Redirect.PIPE);      // hacia un interno
                            }
                        }
                        grupo.add(pb);
                    }

                    // startPipeline crea todos los procesos y los une con tuberías del sistema
                    // operativo: la salida de cada uno es la entrada del siguiente.
                    List<Process> iniciados = ProcessBuilder.startPipeline(grupo);
                    procesos.addAll(iniciados);

                    if (anterior != null && cmds.get(i).entrada == null) {
                        bombear(anterior, iniciados.get(0).getOutputStream());
                    }
                    boolean grupoEsElFinal = (j == n);
                    anterior = grupoEsElFinal ? null : iniciados.get(iniciados.size() - 1).getInputStream();
                    i = j;
                }
            }
        } catch (IOException e) {
            for (Process p : procesos) p.destroyForcibly();
            informarErrorAlIniciar(e);
            return;
        }

        if (fondo) {
            sesion.getTrabajos().registrar(procesos, hilos, texto);
            return;                                    // NO esperamos: volvemos al prompt
        }

        // Primer plano: esperar a que termine todo.
        Consola.limpiarInterrupcion();
        Consola.setComandoEnCurso(true);
        try {
            for (Thread h : hilos) h.join();
            int codigo = 0;
            for (Process p : procesos) codigo = p.waitFor();      // waitFor = esperar al hijo
            boolean ultimoEsProceso = !ComandosInternos.existe(cmds.get(n - 1).nombre());
            if (ultimoEsProceso) informarFin(procesos.get(procesos.size() - 1), codigo);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            Consola.setComandoEnCurso(false);
        }
    }

    /**
     * Las palabras que recibe el programa. El parser quita las comillas, pero FIND de Windows
     * exige el texto a buscar entre comillas (find "TTL"), así que se las devolvemos.
     */
    private static List<String> argumentosPrograma(Comando c) {
        String prog = c.nombre().toLowerCase();
        if (!Consola.ES_WINDOWS || !(prog.equals("find") || prog.equals("find.exe"))) return c.args;
        List<String> args = new ArrayList<>(c.args);
        for (int k = 1; k < args.size(); k++) {
            String a = args.get(k);
            if (a.startsWith("/")) continue;                     // opciones: /c /i /v /n
            if (!a.startsWith("\"")) args.set(k, "\"" + a + "\"");
            break;                                               // solo el primero es el texto
        }
        return args;
    }

    /** Copia lo que llega de "de" hacia "a" en un hilo aparte (une una etapa interna con un proceso). */
    private static void bombear(InputStream de, OutputStream a) {
        Thread bomba = new Thread(() -> {
            try (de; a) {
                de.transferTo(a);
            } catch (IOException e) {
                // el proceso de destino terminó antes de leerlo todo: no es un error
            }
        }, "bomba");
        bomba.setDaemon(true);
        bomba.start();
    }

    // ================================================================= mensajes

    /** Informa cómo terminó un proceso en primer plano, si no terminó normalmente. */
    private static void informarFin(Process p, int codigo) {
        if (codigo == 0) return;
        if ((Consola.ES_WINDOWS && codigo == CTRL_C_WINDOWS) || (!Consola.ES_WINDOWS && codigo == 130)) {
            System.out.println();                      // Ctrl+C: solo un salto de línea, como Bash
            return;
        }
        System.err.println(Consola.amarillo("El proceso " + p.pid() + " " + describirCodigo(codigo) + "."));
    }

    /** Explica un código de salida en palabras. */
    public static String describirCodigo(int c) {
        if (Consola.ES_WINDOWS) {
            if (c == CTRL_C_WINDOWS) return "fue interrumpido con Ctrl+C";
            return "terminó con código " + c + (c == 1 ? " (error, o finalizado a la fuerza)" : "");
        }
        if (c > 128) {                                 // Linux: 128 + número de la señal
            int s = c - 128;
            String nombre = switch (s) {
                case 2 -> " (SIGINT)";
                case 9 -> " (SIGKILL)";
                case 15 -> " (SIGTERM)";
                default -> "";
            };
            return "fue terminado por la señal " + s + nombre;
        }
        return "terminó con código " + c;
    }

    /** Traduce los errores al crear procesos o abrir archivos. */
    private static void informarErrorAlIniciar(IOException e) {
        String msg = e.getMessage() == null ? e.toString() : e.getMessage();
        if (msg.startsWith("Cannot run program")) {
            String programa = msg.substring(msg.indexOf('"') + 1, msg.indexOf('"', msg.indexOf('"') + 1));
            // El sistema operativo devuelve un número de error: 2 = no existe; 5 (Windows) o 13 (Linux) = acceso denegado.
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("error[=:] ?(\\d+)").matcher(msg);
            int numero = m.find() ? Integer.parseInt(m.group(1)) : -1;
            if (numero == -1 && msg.contains("): ")) {
                // No fue el programa sino el archivo de una redirección:  ...): C:\x.txt (Acceso denegado)
                String resto = msg.substring(msg.indexOf("): ") + 3);
                int a = resto.lastIndexOf(" (");
                String archivo = a > 0 ? resto.substring(0, a) : resto;
                String razon = a > 0 ? resto.substring(a + 2, resto.length() - 1) : "";
                Consola.error("Redirección", "No se puede abrir '" + archivo + "': " + razon);
            } else if (numero == 2) {
                Consola.error(programa, "El término '" + programa + "' no se reconoce como nombre de un cmdlet, "
                        + "función o programa ejecutable.");
            } else if (numero == 5 || numero == 13) {
                Consola.error(programa, "Acceso denegado: no tienes permiso para ejecutar '" + programa + "'.");
            } else {
                Consola.error(programa, msg);
            }
        } else {
            Consola.error("Redirección", msg);
        }
    }

    /** De "C:\\x.txt (Acceso denegado)" se queda con "Acceso denegado". */
    private static String motivo(IOException e) {
        String m = e.getMessage() == null ? e.toString() : e.getMessage();
        int a = m.lastIndexOf('(');
        return (a >= 0 && m.endsWith(")")) ? m.substring(a + 1, m.length() - 1) : m;
    }

    private static void cerrarSinError(java.io.Closeable c) {
        try {
            if (c != null) c.close();
        } catch (IOException e) { /* nada */ }
    }
}
