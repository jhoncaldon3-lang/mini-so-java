package minishell.comandos;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import minishell.Sesion;
import minishell.consola.Consola;

/**
 * mem_status: diagnóstico de memoria.
 *
 * De dónde sale cada dato:
 *  - OperatingSystemMXBean: Java le pregunta al sistema operativo
 *      (Windows: llamada GlobalMemoryStatusEx;  Linux: sysinfo y /proc).
 *  - /proc/meminfo (solo Linux): el archivo que publica el kernel, leído directamente.
 *  - MemoryMXBean: cómo está asignada la memoria dentro de esta shell (la máquina virtual de Java).
 *
 * Uso: mem_status          una lectura
 *      mem_status -w 2     se actualiza cada 2 segundos hasta pulsar Ctrl+C
 */
public final class MemStatus {

    private MemStatus() { }

    public static int ejecutar(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws Exception {
        int intervalo = 0;
        if (args.size() >= 3 && args.get(1).equals("-w")) intervalo = Integer.parseInt(args.get(2));
        boolean pantalla = (out == System.out);

        if (intervalo <= 0) {
            reporte(out, pantalla);
            return 0;
        }

        // Tiempo real: se repite hasta que llegue un Ctrl+C. La shell no muere:
        // su manejador de Ctrl+C solo marca la interrupción, y aquí la revisamos.
        Consola.limpiarInterrupcion();
        while (!Consola.fueInterrumpido()) {
            if (pantalla) Consola.limpiarPantalla();
            reporte(out, pantalla);
            out.println();
            out.println("Actualizando cada " + intervalo + " s. Pulsa Ctrl+C para salir.");
            out.flush();
            for (int i = 0; i < intervalo * 10 && !Consola.fueInterrumpido(); i++) {
                Thread.sleep(100);                       // espera en pedacitos para reaccionar rápido
            }
        }
        out.println();
        return 0;
    }

    private static void reporte(PrintStream out, boolean pantalla) throws IOException {
        java.lang.management.OperatingSystemMXBean base = ManagementFactory.getOperatingSystemMXBean();
        out.println(titulo("=== Estado de la memoria ===", pantalla) + "   ("
                + base.getName() + ", " + base.getAvailableProcessors() + " procesadores, "
                + ProcessHandle.allProcesses().count() + " procesos)");
        out.println();

        if (base instanceof com.sun.management.OperatingSystemMXBean os) {
            // --- Memoria física ---
            long total = os.getTotalMemorySize();
            long libre = os.getFreeMemorySize();
            out.println(titulo("Memoria física (RAM)", pantalla));
            out.printf("  Total: %,10.1f MB   Usada: %,10.1f MB   Libre: %,10.1f MB%n",
                    mb(total), mb(total - libre), mb(libre));
            out.print("  Uso: ");
            barra(out, total == 0 ? 0 : 100.0 * (total - libre) / total, pantalla);

            // --- Memoria virtual del sistema ---
            long vTotal = os.getTotalSwapSpaceSize();
            long vLibre = os.getFreeSwapSpaceSize();
            out.println();
            out.println(titulo(Consola.ES_WINDOWS
                    ? "Memoria virtual (RAM + archivo de paginación)"
                    : "Memoria de intercambio (swap)", pantalla));
            if (vTotal == 0) {
                out.println("  No hay memoria de intercambio configurada.");
            } else {
                out.printf("  Total: %,10.1f MB   Usada: %,10.1f MB   Libre: %,10.1f MB%n",
                        mb(vTotal), mb(vTotal - vLibre), mb(vLibre));
                out.print("  Uso: ");
                barra(out, 100.0 * (vTotal - vLibre) / vTotal, pantalla);
            }
        }

        // --- Detalle del kernel (solo Linux) ---
        Path meminfo = Paths.get("/proc/meminfo");
        if (Files.isReadable(meminfo)) {
            Map<String, Long> m = leerMeminfo(meminfo);
            out.println();
            out.println(titulo("Detalle de /proc/meminfo", pantalla));
            out.printf("  Disponible: %,10.1f MB   Caché: %,10.1f MB%n",
                    kb(m.get("MemAvailable")), kb(m.get("Cached")));
            out.printf("  Comprometida: %,10.1f MB de un límite de %,10.1f MB%n",
                    kb(m.get("Committed_AS")), kb(m.get("CommitLimit")));
        }

        // --- Estado de la asignación en esta shell ---
        MemoryMXBean memoria = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memoria.getHeapMemoryUsage();
        MemoryUsage fuera = memoria.getNonHeapMemoryUsage();
        long recolecciones = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            recolecciones += Math.max(0, gc.getCollectionCount());
        }
        out.println();
        out.println(titulo("Asignación de memoria en esta shell (PID " + ProcessHandle.current().pid() + ")", pantalla));
        if (base instanceof com.sun.management.OperatingSystemMXBean os) {
            out.printf("  Memoria virtual comprometida del proceso: %,10.1f MB%n", mb(os.getCommittedVirtualMemorySize()));
        }
        out.printf("  Heap (objetos): usado %,.1f MB | reservado %,.1f MB | máximo %,.1f MB%n",
                mb(heap.getUsed()), mb(heap.getCommitted()), mb(heap.getMax()));
        out.print("  Uso del heap: ");
        barra(out, heap.getMax() > 0 ? 100.0 * heap.getUsed() / heap.getMax() : 0, pantalla);
        out.printf("  Fuera del heap (código y clases): %,.1f MB | Recolecciones de basura: %d%n",
                mb(fuera.getUsed()), recolecciones);
    }

    /** Lee /proc/meminfo: cada línea es como "MemTotal:  8045432 kB". */
    private static Map<String, Long> leerMeminfo(Path p) throws IOException {
        Map<String, Long> datos = new HashMap<>();
        for (String linea : Files.readAllLines(p)) {
            String[] partes = linea.split(":\\s+");
            if (partes.length == 2) {
                datos.put(partes[0], Long.parseLong(partes[1].replace("kB", "").trim()));
            }
        }
        return datos;
    }

    private static String titulo(String t, boolean pantalla) {
        return pantalla ? Consola.cian(t) : t;
    }

    /** Dibuja una barra como [##########----------]  50.0 % (verde, amarilla o roja). */
    private static void barra(PrintStream out, double porcentaje, boolean pantalla) {
        int ancho = 30;
        int llenos = (int) Math.round(porcentaje / 100.0 * ancho);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ancho; i++) sb.append(i < llenos ? '#' : '-');
        String b = sb.toString();
        if (pantalla) {
            b = porcentaje < 60 ? Consola.verde(b) : porcentaje < 85 ? Consola.amarillo(b) : Consola.rojo(b);
        }
        out.printf("[%s] %5.1f %%%n", b, porcentaje);
    }

    private static double mb(long bytes) { return bytes / (1024.0 * 1024.0); }

    private static double kb(Long kilobytes) { return kilobytes == null ? 0 : kilobytes / 1024.0; }
}
