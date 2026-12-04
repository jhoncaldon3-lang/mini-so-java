package minishell.ejecucion;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import minishell.consola.Consola;

/**
 * Lista de trabajos (jobs) en segundo plano.
 *
 * Un trabajo es lo que se lanzó con "&": uno o varios procesos (si era una tubería)
 * y, si la tubería tenía comandos internos, los hilos que los ejecutan.
 * Antes de cada prompt la shell revisa cuáles terminaron y lo avisa, como Bash.
 *
 * Los métodos son "synchronized" porque pueden llamarse desde distintos hilos
 * (por ejemplo, kill dentro de una tubería corre en su propio hilo).
 */
public class Trabajos {

    public static class Trabajo {
        public final int id;
        public final List<Process> procesos;
        public final List<Thread> hilos;
        public final String texto;
        boolean terminadoConKill = false;

        Trabajo(int id, List<Process> procesos, List<Thread> hilos, String texto) {
            this.id = id;
            this.procesos = procesos;
            this.hilos = hilos;
            this.texto = texto;
        }

        boolean estaVivo() {
            for (Process p : procesos) if (p.isAlive()) return true;
            for (Thread h : hilos) if (h.isAlive()) return true;
            return false;
        }

        String pids() {
            if (procesos.isEmpty()) return "(hilo)";
            StringBuilder sb = new StringBuilder();
            for (Process p : procesos) {
                if (sb.length() > 0) sb.append(',');
                sb.append(p.pid());
            }
            return sb.toString();
        }
    }

    private final List<Trabajo> lista = new ArrayList<>();
    private int siguienteId = 1;

    /** Registra un trabajo nuevo y muestra  [número] PID  (mismo formato que Bash). */
    public synchronized void registrar(List<Process> procesos, List<Thread> hilos, String texto) {
        Trabajo t = new Trabajo(siguienteId++, procesos, hilos, texto);
        lista.add(t);
        String pid = procesos.isEmpty() ? "(hilo)" : String.valueOf(procesos.get(procesos.size() - 1).pid());
        System.out.println("[" + t.id + "] " + pid);
    }

    /** Avisa de los trabajos que ya terminaron y los quita de la lista. No espera a nadie. */
    public synchronized void revisar() {
        Iterator<Trabajo> it = lista.iterator();
        while (it.hasNext()) {
            Trabajo t = it.next();
            if (t.estaVivo()) continue;

            if (t.terminadoConKill) {
                System.out.println(Consola.amarillo("[" + t.id + "]  Terminado con kill\t" + t.texto));
            } else if (t.procesos.isEmpty()) {
                System.out.println(Consola.verde("[" + t.id + "]  Hecho\t" + t.texto));
            } else {
                // exitValue(): el código con que terminó el último proceso del trabajo
                int codigo = t.procesos.get(t.procesos.size() - 1).exitValue();
                if (codigo == 0) {
                    System.out.println(Consola.verde("[" + t.id + "]  Hecho\t" + t.texto));
                } else {
                    System.out.println(Consola.amarillo("[" + t.id + "]  Terminó: "
                            + Ejecutor.describirCodigo(codigo) + "\t" + t.texto));
                }
            }
            it.remove();
        }
    }

    /** Tabla al estilo de Get-Job. */
    public synchronized void listar(PrintStream out) {
        if (lista.isEmpty()) {
            out.println("(no hay trabajos en segundo plano)");
            return;
        }
        out.printf("%-4s %-16s %-10s %s%n", "Id", "PID", "Estado", "Comando");
        out.printf("%-4s %-16s %-10s %s%n", "--", "---", "------", "-------");
        for (Trabajo t : lista) {
            out.printf("%-4d %-16s %-10s %s%n", t.id, t.pids(), t.estaVivo() ? "Running" : "Completed", t.texto);
        }
    }

    public synchronized Trabajo buscar(int id) {
        for (Trabajo t : lista) if (t.id == id) return t;
        return null;
    }

    public synchronized void marcarTerminadoConKill(long pid) {
        for (Trabajo t : lista) {
            for (Process p : t.procesos) if (p.pid() == pid) t.terminadoConKill = true;
        }
    }

    public synchronized boolean hayActivos() {
        for (Trabajo t : lista) if (t.estaVivo()) return true;
        return false;
    }
}
