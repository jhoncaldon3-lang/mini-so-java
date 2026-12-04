package minishell;

import java.nio.file.Path;
import java.nio.file.Paths;

import minishell.ejecucion.Trabajos;

/**
 * Sesion: el estado de la shell mientras está abierta.
 *  - la carpeta actual (la que se ve en el prompt)
 *  - la lista de trabajos en segundo plano
 *  - si el usuario pidió salir
 */
public class Sesion {

    private Path directorioActual;
    private boolean salir = false;
    private final Trabajos trabajos = new Trabajos();

    public Sesion() {
        // La shell empieza en la carpeta desde donde se abrió.
        directorioActual = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
    }

    public Path getDirectorio() {
        return directorioActual;
    }

    public void setDirectorio(Path nuevo) {
        directorioActual = nuevo;
    }

    /**
     * Convierte una ruta escrita por el usuario en una ruta completa.
     * Java no deja cambiar la carpeta actual del proceso (no existe un "chdir"),
     * así que cada ruta relativa se resuelve a mano contra directorioActual.
     *   "notas.txt"  ->  C:\proyectos\notas.txt
     *   "~"          ->  carpeta personal del usuario
     */
    public Path resolver(String ruta) {
        if (ruta.equals("~")) return Paths.get(System.getProperty("user.home"));
        if (ruta.startsWith("~/") || ruta.startsWith("~\\")) {
            return Paths.get(System.getProperty("user.home")).resolve(ruta.substring(2)).normalize();
        }
        return directorioActual.resolve(ruta).normalize();
    }

    public Trabajos getTrabajos() {
        return trabajos;
    }

    public boolean debeSalir() {
        return salir;
    }

    public void pedirSalida() {
        salir = true;
    }
}
