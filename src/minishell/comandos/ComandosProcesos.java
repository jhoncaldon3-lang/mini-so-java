package minishell.comandos;

import java.io.BufferedReader;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import minishell.Sesion;
import minishell.consola.Consola;
import minishell.ejecucion.Trabajos;

/** Comandos internos sobre procesos: ps, kill, jobs. */
public final class ComandosProcesos {

    private ComandosProcesos() { }

    /** Nombre corto del programa de un proceso, o "?" si el sistema no nos deja verlo. */
    private static String nombreDe(ProcessHandle ph) {
        return ph.info().command()
                .map(c -> Paths.get(c).getFileName().toString())
                .orElse("?");
    }

    /**
     * ps [filtro] [-hijos]  -  lista los procesos del sistema con su PID y el PID de su padre (PPID).
     * Marca los que son hijos de Mini-SO, para comprobar que la shell los creó.
     */
    public static int ps(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        String filtro = null;
        boolean soloHijos = false;
        for (String a : args.subList(1, args.size())) {
            if (a.equalsIgnoreCase("-hijos")) soloHijos = true;
            else if (!a.startsWith("-")) filtro = a.toLowerCase();
        }

        long yo = ProcessHandle.current().pid();
        Stream<ProcessHandle> procesos = soloHijos
                ? ProcessHandle.current().descendants()
                : ProcessHandle.allProcesses();

        out.printf("%8s %8s  %s%n", "PID", "PPID", "Nombre");
        out.printf("%8s %8s  %s%n", "---", "----", "------");
        int total = 0;
        for (ProcessHandle ph : procesos.sorted(Comparator.comparingLong(ProcessHandle::pid)).toList()) {
            String nombre = nombreDe(ph);
            if (filtro != null && !nombre.toLowerCase().contains(filtro)) continue;
            long padre = ph.parent().map(ProcessHandle::pid).orElse(0L);
            String nota = "";
            if (ph.pid() == yo) nota = "   <- Mini-SO (esta shell)";
            else if (padre == yo) nota = "   <- hijo de Mini-SO";
            out.printf("%8d %8d  %s%s%n", ph.pid(), padre, nombre, nota.isEmpty() ? "" : Consola.verde(nota));
            total++;
        }
        out.println(total + " procesos.");
        return 0;
    }

    /**
     * kill [-9] <pid | %n>  -  termina un proceso (por su PID) o un trabajo de fondo (%1, %2...).
     * También como PowerShell:  Stop-Process -Id 1234 -Force
     */
    public static int kill(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        boolean forzar = false;
        List<String> objetivos = new ArrayList<>();
        for (String a : args.subList(1, args.size())) {
            if (a.equals("-9") || a.equalsIgnoreCase("-Force") || a.equals("-f") || a.equalsIgnoreCase("/F")) forzar = true;
            else if (a.equalsIgnoreCase("-Id") || a.equalsIgnoreCase("/PID")) { /* el número viene después */ }
            else objetivos.add(a);
        }
        if (objetivos.isEmpty()) throw new IllegalArgumentException("Uso: kill [-9] <pid>   o   kill %<número de trabajo>");

        int errores = 0;
        for (String objetivo : objetivos) {
            if (objetivo.startsWith("%")) {
                Trabajos.Trabajo t = s.getTrabajos().buscar(Integer.parseInt(objetivo.substring(1)));
                if (t == null) {
                    Consola.error("kill", "No existe el trabajo " + objetivo + ".");
                    errores++;
                    continue;
                }
                for (Process p : t.procesos) terminar(p.toHandle(), forzar, s, out);
            } else {
                long pid = Long.parseLong(objetivo);
                if (pid == ProcessHandle.current().pid()) {
                    Consola.error("kill", "No puedes terminar la propia shell con kill; usa exit.");
                    errores++;
                    continue;
                }
                Optional<ProcessHandle> ph = ProcessHandle.of(pid);
                if (ph.isEmpty()) {
                    Consola.error("kill", "No existe un proceso con el PID " + pid + ".");
                    errores++;
                    continue;
                }
                if (!terminar(ph.get(), forzar, s, out)) errores++;
            }
        }
        return errores == 0 ? 0 : 1;
    }

    /**
     * Pide al sistema operativo que termine el proceso.
     *  destroy()         -> terminación normal (Linux: señal SIGTERM)
     *  destroyForcibly() -> terminación forzada (Linux: SIGKILL; Windows: TerminateProcess)
     * Devuelve false si el sistema lo niega (por ejemplo, un proceso del sistema: acceso denegado).
     */
    private static boolean terminar(ProcessHandle ph, boolean forzar, Sesion s, PrintStream out) {
        if (!ph.isAlive()) return true;
        boolean ok = forzar ? ph.destroyForcibly() : ph.destroy();
        if (!ok) {
            Consola.error("kill", "Acceso denegado: el sistema no permitió terminar el proceso " + ph.pid() + ".");
            return false;
        }
        s.getTrabajos().marcarTerminadoConKill(ph.pid());
        out.println(Consola.amarillo("Se pidió terminar el proceso " + ph.pid() + " (" + nombreDe(ph) + ")"
                + (forzar ? " de forma forzada." : ".")));
        return true;
    }

    /** jobs  -  lista los trabajos en segundo plano. */
    public static int jobs(List<String> args, Sesion s, BufferedReader in, PrintStream out) {
        s.getTrabajos().listar(out);
        return 0;
    }
}
