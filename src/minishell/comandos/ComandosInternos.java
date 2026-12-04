package minishell.comandos;

import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Tabla de comandos internos: nombre -> código que lo ejecuta.
 * Para agregar un comando nuevo basta con una línea más en el bloque static.
 */
public final class ComandosInternos {

    private ComandosInternos() { }

    private static final Map<String, ComandoInterno> TABLA = new HashMap<>();

    static {
        // Generales (ComandosGenerales.java)
        TABLA.put("cd",   ComandosGenerales::cd);
        TABLA.put("pwd",  ComandosGenerales::pwd);
        TABLA.put("echo", ComandosGenerales::echo);
        TABLA.put("cls",  ComandosGenerales::cls);
        TABLA.put("help", ComandosGenerales::help);
        TABLA.put("exit", ComandosGenerales::exit);

        // Archivos y carpetas: modifican el computador (ComandosArchivos.java)
        TABLA.put("ls",    ComandosArchivos::ls);
        TABLA.put("mkdir", ComandosArchivos::mkdir);
        TABLA.put("touch", ComandosArchivos::touch);
        TABLA.put("rm",    ComandosArchivos::rm);
        TABLA.put("rmdir", ComandosArchivos::rmdir);
        TABLA.put("cp",    ComandosArchivos::cp);
        TABLA.put("mv",    ComandosArchivos::mv);
        TABLA.put("cat",   ComandosArchivos::cat);

        // Procesos (ComandosProcesos.java)
        TABLA.put("ps",   ComandosProcesos::ps);
        TABLA.put("kill", ComandosProcesos::kill);
        TABLA.put("jobs", ComandosProcesos::jobs);

        // Requisitos especiales del proyecto
        TABLA.put("buscar_texto", BuscarTexto::ejecutar);
        TABLA.put("mem_status",   MemStatus::ejecutar);
    }

    public static boolean existe(String nombre) {
        return TABLA.containsKey(nombre.toLowerCase(Locale.ROOT));
    }

    public static ComandoInterno buscar(String nombre) {
        return TABLA.get(nombre.toLowerCase(Locale.ROOT));
    }

    /** Convierte un error de Java en un mensaje claro en español. */
    public static String describirError(Exception e) {
        if (e instanceof NoSuchFileException x)
            return "No se encuentra la ruta '" + x.getFile() + "' porque no existe.";
        if (e instanceof FileAlreadyExistsException x)
            return "Ya existe un elemento con el nombre '" + x.getFile() + "'.";
        if (e instanceof DirectoryNotEmptyException x)
            return "La carpeta '" + x.getFile() + "' no está vacía. Usa -r para borrarla con todo su contenido.";
        if (e instanceof AccessDeniedException x)
            return "Acceso denegado a '" + x.getFile() + "'.";
        if (e instanceof NotDirectoryException x)
            return "'" + x.getFile() + "' no es una carpeta.";
        if (e instanceof FileSystemException x)
            return x.getFile() + ": " + (x.getReason() != null ? x.getReason() : "error del sistema de archivos");
        if (e instanceof InvalidPathException x)
            return "La ruta no es válida: " + x.getInput();
        if (e instanceof NumberFormatException)
            return "Se esperaba un número.";
        if (e instanceof IllegalArgumentException)
            return e.getMessage();
        return e.toString();
    }
}
