package minishell.comandos;

import java.io.BufferedReader;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

import minishell.Sesion;
import minishell.consola.Consola;

/**
 * buscar_texto: busca una palabra en un archivo grande repartiendo el trabajo entre varios hilos.
 *
 * Todos los hilos comparten la pantalla y un contador de coincidencias: eso es una SECCIÓN CRÍTICA.
 * Para evitar condiciones de carrera se protege con un MUTEX (ReentrantLock) o con un SEMÁFORO.
 *
 * Uso: buscar_texto <palabra> <archivo> [hilos] [--semaforo | --sin-mutex]
 *   --semaforo   usa un semáforo (Semaphore) en vez del mutex
 *   --sin-mutex  quita la protección, para DEMOSTRAR la condición de carrera
 */
public class BuscarTexto {

    private enum Modo { MUTEX, SEMAFORO, SIN_PROTECCION }

    // ---------- Datos COMPARTIDOS por todos los hilos de una búsqueda ----------
    private final List<String> lineas;
    private final String palabra;
    private final PrintStream salida;
    private final boolean colores;
    private final Modo modo;
    private int totalCoincidencias = 0;                          // el recurso compartido
    private final ReentrantLock candado = new ReentrantLock();   // mutex
    private final Semaphore semaforo = new Semaphore(1);         // semáforo de 1 permiso

    private BuscarTexto(List<String> lineas, String palabra, PrintStream salida, Modo modo) {
        this.lineas = lineas;
        this.palabra = palabra;
        this.salida = salida;
        this.colores = (salida == System.out);
        this.modo = modo;
    }

    /** Punto de entrada del comando interno. */
    public static int ejecutar(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws Exception {
        if (args.size() < 3) {
            throw new IllegalArgumentException("Uso: buscar_texto <palabra> <archivo> [hilos] [--semaforo | --sin-mutex]");
        }
        String palabra = args.get(1);
        Path archivo = s.resolver(args.get(2));
        int nHilos = 4;
        Modo modo = Modo.MUTEX;
        for (String a : args.subList(3, args.size())) {
            if (a.equals("--sin-mutex")) modo = Modo.SIN_PROTECCION;
            else if (a.equals("--semaforo")) modo = Modo.SEMAFORO;
            else nHilos = Integer.parseInt(a);
        }
        nHilos = Math.max(1, Math.min(nHilos, 64));

        if (!Files.exists(archivo)) throw new NoSuchFileException(archivo.toString());
        List<String> lineas = ComandosArchivos.leerLineas(archivo);    // 1. cargar el archivo
        if (lineas.isEmpty()) nHilos = 1;
        else nHilos = Math.min(nHilos, lineas.size());                  // no más hilos que líneas

        new BuscarTexto(lineas, palabra, out, modo).buscar(nHilos);
        return 0;
    }

    /** El trabajo de UN hilo: revisar las líneas [inicio, fin). */
    private class Buscador implements Runnable {
        private final int id, inicio, fin;

        Buscador(int id, int inicio, int fin) {
            this.id = id;
            this.inicio = inicio;
            this.fin = fin;
        }

        @Override
        public void run() {
            for (int i = inicio; i < fin; i++) {
                if (Consola.fueInterrumpido()) return;               // Ctrl+C: parar
                if (!lineas.get(i).contains(palabra)) continue;      // no está

                entrar();
                try {
                    // ===== SECCIÓN CRÍTICA =====
                    // Se imprime en tres partes a propósito: sin protección, otro hilo
                    // puede colarse entre ellas y la línea sale mezclada.
                    String etiqueta = "[Hilo " + id + "]";
                    salida.print((colores ? Consola.cian(etiqueta) : etiqueta) + " ");
                    salida.print("línea " + (i + 1) + ": ");
                    salida.println(lineas.get(i));

                    // Incremento en dos pasos (leer y luego escribir). Thread.yield() cede el
                    // procesador justo en medio para que la carrera se vea en la demostración.
                    int copia = totalCoincidencias;
                    if (modo == Modo.SIN_PROTECCION) Thread.yield();
                    totalCoincidencias = copia + 1;
                } finally {
                    salir();     // en "finally": se libera SIEMPRE, aunque ocurra un error
                }
            }
        }
    }

    private void entrar() {
        if (modo == Modo.MUTEX) candado.lock();
        else if (modo == Modo.SEMAFORO) semaforo.acquireUninterruptibly();
    }

    private void salir() {
        if (modo == Modo.MUTEX) candado.unlock();
        else if (modo == Modo.SEMAFORO) semaforo.release();
    }

    private void buscar(int nHilos) throws InterruptedException {
        // 2. Repartir las líneas: cada hilo recibe un bloque; los primeros reciben el sobrante.
        int n = lineas.size();
        int porHilo = n / nHilos;
        int sobran = n % nHilos;

        long t0 = System.nanoTime();
        List<Thread> hilos = new ArrayList<>();
        int inicio = 0;
        for (int i = 0; i < nHilos; i++) {
            int fin = inicio + porHilo + (i < sobran ? 1 : 0);
            Thread h = new Thread(new Buscador(i + 1, inicio, fin), "buscador-" + (i + 1));
            hilos.add(h);
            h.start();                                          // 3. crear y arrancar el hilo
            inicio = fin;
        }
        for (Thread h : hilos) h.join();                        // 4. esperar a TODOS los hilos
        double ms = (System.nanoTime() - t0) / 1e6;

        // 5. Resumen
        String proteccion = switch (modo) {
            case MUTEX -> "mutex (ReentrantLock)";
            case SEMAFORO -> "semáforo (Semaphore)";
            case SIN_PROTECCION -> "NINGUNA";
        };
        salida.println();
        salida.println("--- Resumen ---");
        salida.printf("Líneas: %d | Hilos: %d | Protección: %s%n", n, nHilos, proteccion);
        salida.printf("Coincidencias: %d | Tiempo: %.2f ms%n", totalCoincidencias, ms);
    }
}
