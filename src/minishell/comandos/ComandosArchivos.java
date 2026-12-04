package minishell.comandos;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import minishell.Sesion;
import minishell.consola.Consola;

/**
 * Comandos internos que trabajan con archivos y carpetas del computador.
 * Usan java.nio.file, que por dentro hace las llamadas al sistema de archivos
 * del sistema operativo (en Windows: CreateDirectoryW, DeleteFileW, MoveFileExW...).
 */
public final class ComandosArchivos {

    private ComandosArchivos() { }

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy     HH:mm");

    // ------------------------------------------------------------------ ls

    /** ls [ruta]  -  lista una carpeta con el formato de Get-ChildItem. */
    public static int ls(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        Path carpeta = s.getDirectorio();
        for (String a : args.subList(1, args.size())) {
            if (!a.startsWith("-")) carpeta = s.resolver(a);        // se ignoran opciones como -a
        }
        if (!Files.exists(carpeta)) throw new NoSuchFileException(carpeta.toString());
        if (!Files.isDirectory(carpeta)) throw new NotDirectoryException(carpeta.toString());

        List<Path> elementos = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(carpeta)) {
            for (Path p : ds) elementos.add(p);
        }
        // Primero las carpetas, luego los archivos; cada grupo en orden alfabético.
        elementos.sort(Comparator.comparing((Path p) -> !Files.isDirectory(p))
                .thenComparing(p -> p.getFileName().toString().toLowerCase()));

        out.println();
        out.println("    Directorio: " + carpeta);
        out.println();
        out.printf("%-6s %26s %14s %s%n", "Mode", "LastWriteTime", "Length", "Name");
        out.printf("%-6s %26s %14s %s%n", "----", "-------------", "------", "----");
        for (Path p : elementos) {
            BasicFileAttributes at;
            try {
                at = Files.readAttributes(p, BasicFileAttributes.class);
            } catch (IOException e) {      // por ejemplo, un acceso directo roto: leemos el enlace mismo
                at = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            }
            boolean dir = at.isDirectory();
            String fecha = LocalDateTime.ofInstant(at.lastModifiedTime().toInstant(), ZoneId.systemDefault()).format(FECHA);
            String tam = dir ? "" : String.valueOf(at.size());
            String nombre = p.getFileName().toString();
            out.printf("%-6s %26s %14s %s%n", dir ? "d-----" : "-a----", fecha, tam,
                    dir && out == System.out ? Consola.cian(nombre) : nombre);
        }
        out.println();
        return 0;
    }

    // ------------------------------------------------------------------ crear

    /** mkdir carpeta...  -  crea carpetas (y las carpetas intermedias que falten). */
    public static int mkdir(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        if (args.size() < 2) throw new IllegalArgumentException("Uso: mkdir <carpeta> [más carpetas...]");
        for (String nombre : args.subList(1, args.size())) {
            Path p = s.resolver(nombre);
            if (Files.exists(p)) throw new FileAlreadyExistsException(p.toString());
            Files.createDirectories(p);
            out.println(Consola.verde("Carpeta creada: ") + p);
        }
        return 0;
    }

    /**
     * touch archivo...  -  crea archivos vacíos (si ya existen, actualiza su fecha).
     * Como New-Item de PowerShell, acepta  -ItemType Directory  para crear carpetas.
     */
    public static int touch(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        boolean carpeta = false;
        List<String> nombres = new ArrayList<>();
        for (int i = 1; i < args.size(); i++) {
            String a = args.get(i);
            if (a.equalsIgnoreCase("-ItemType") && i + 1 < args.size()) {
                carpeta = args.get(++i).toLowerCase().startsWith("dir");
            } else if (a.equalsIgnoreCase("-Name") || a.equalsIgnoreCase("-Path")) {
                // se aceptan por compatibilidad con PowerShell; el valor viene después
            } else {
                nombres.add(a);
            }
        }
        if (nombres.isEmpty()) throw new IllegalArgumentException("Uso: New-Item <archivo>  o  New-Item -ItemType Directory <carpeta>");

        for (String nombre : nombres) {
            Path p = s.resolver(nombre);
            if (carpeta) {
                if (Files.exists(p)) throw new FileAlreadyExistsException(p.toString());
                Files.createDirectories(p);
                out.println(Consola.verde("Carpeta creada: ") + p);
            } else if (Files.exists(p)) {
                Files.setLastModifiedTime(p, FileTime.fromMillis(System.currentTimeMillis()));
            } else {
                Files.createFile(p);
                out.println(Consola.verde("Archivo creado: ") + p);
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ borrar

    /** ¿Es una opción de "borrar todo lo de adentro"? Acepta las formas de Linux, PowerShell y cmd. */
    private static boolean esRecursivo(String a) {
        return a.equals("-r") || a.equals("-R") || a.equals("-rf") || a.equals("-fr")
                || a.equalsIgnoreCase("-Recurse") || a.equalsIgnoreCase("/s");
    }

    /**
     * rm [-r] ruta...  -  borra archivos o carpetas. Acepta comodines: del *.txt
     * OJO: borra de verdad, no envía a la papelera de reciclaje.
     */
    public static int rm(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        boolean recursivo = false;
        List<String> rutas = new ArrayList<>();
        for (String a : args.subList(1, args.size())) {
            if (esRecursivo(a)) recursivo = true;
            else if (a.equalsIgnoreCase("-Force") || a.equals("-f") || a.equalsIgnoreCase("/q")) { /* aceptada */ }
            else rutas.add(a);
        }
        if (rutas.isEmpty()) throw new IllegalArgumentException("Uso: rm [-r] <archivo o carpeta> [más...]");

        for (String r : rutas) {
            List<Path> objetivos = expandirComodines(r, s);
            if (objetivos.isEmpty()) throw new NoSuchFileException(s.resolver(r).toString());
            for (Path p : objetivos) {
                if (p.getParent() == null || p.equals(s.getDirectorio()) || s.getDirectorio().startsWith(p)) {
                    throw new IllegalArgumentException("Por seguridad no se puede borrar '" + p
                            + "' (es la raíz o contiene la carpeta actual).");
                }
                if (Files.isDirectory(p) && recursivo) {
                    borrarArbol(p);
                } else {
                    Files.delete(p);   // si es una carpeta con contenido lanza DirectoryNotEmptyException
                }
                out.println(Consola.amarillo("Eliminado: ") + p);
            }
        }
        return 0;
    }

    /** Borra una carpeta y todo su contenido: primero lo más profundo, al final la carpeta. */
    private static void borrarArbol(Path raiz) throws IOException {
        List<Path> todo;
        try (Stream<Path> recorrido = Files.walk(raiz)) {
            todo = recorrido.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path p : todo) Files.delete(p);
    }

    /** rmdir carpeta  -  borra una carpeta solo si está vacía. */
    public static int rmdir(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        if (args.size() < 2) throw new IllegalArgumentException("Uso: rmdir <carpeta>");
        for (String a : args.subList(1, args.size())) {
            if (esRecursivo(a) || a.equalsIgnoreCase("/q")) continue;
            Path p = s.resolver(a);
            if (!Files.exists(p)) throw new NoSuchFileException(p.toString());
            if (!Files.isDirectory(p)) throw new NotDirectoryException(p.toString());
            Files.delete(p);
            out.println(Consola.amarillo("Carpeta eliminada: ") + p);
        }
        return 0;
    }

    /** Convierte "*.txt" en la lista de archivos que coinciden. Sin comodines, devuelve la ruta tal cual. */
    private static List<Path> expandirComodines(String patron, Sesion s) throws IOException {
        Path ruta = s.resolver(patron);
        String nombre = ruta.getFileName() == null ? "" : ruta.getFileName().toString();
        if (!nombre.contains("*") && !nombre.contains("?")) {
            return Files.exists(ruta) ? List.of(ruta) : List.of();
        }
        List<Path> resultado = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(ruta.getParent(), nombre)) {
            for (Path p : ds) resultado.add(p);
        }
        return resultado;
    }

    // ------------------------------------------------------------------ copiar y mover

    /** cp [-r] origen destino  -  copia un archivo, o una carpeta completa con -r. */
    public static int cp(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        boolean recursivo = false;
        List<String> rutas = new ArrayList<>();
        for (String a : args.subList(1, args.size())) {
            if (esRecursivo(a)) recursivo = true; else rutas.add(a);
        }
        if (rutas.size() != 2) throw new IllegalArgumentException("Uso: cp [-r] <origen> <destino>");

        Path origen = s.resolver(rutas.get(0));
        Path destino = destinoFinal(origen, s.resolver(rutas.get(1)));
        if (!Files.exists(origen)) throw new NoSuchFileException(origen.toString());

        if (Files.isDirectory(origen)) {
            if (!recursivo) throw new IllegalArgumentException("'" + origen + "' es una carpeta. Usa cp -r para copiarla.");
            List<Path> todo;
            try (Stream<Path> recorrido = Files.walk(origen)) {
                todo = recorrido.toList();     // en orden: primero la carpeta, luego lo de adentro
            }
            for (Path p : todo) {
                Path copia = destino.resolve(origen.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(copia);
                else Files.copy(p, copia, StandardCopyOption.REPLACE_EXISTING);
            }
        } else {
            Files.copy(origen, destino, StandardCopyOption.REPLACE_EXISTING);
        }
        out.println(Consola.verde("Copiado: ") + origen + " -> " + destino);
        return 0;
    }

    /** mv origen destino  -  mueve o cambia de nombre. */
    public static int mv(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        if (args.size() != 3) throw new IllegalArgumentException("Uso: mv <origen> <destino>");
        Path origen = s.resolver(args.get(1));
        Path destino = destinoFinal(origen, s.resolver(args.get(2)));
        if (!Files.exists(origen)) throw new NoSuchFileException(origen.toString());
        Files.move(origen, destino);       // si el destino ya existe lanza FileAlreadyExistsException
        out.println(Consola.verde("Movido: ") + origen + " -> " + destino);
        return 0;
    }

    /** Si el destino es una carpeta que ya existe, el elemento va DENTRO de ella. */
    private static Path destinoFinal(Path origen, Path destino) {
        if (Files.isDirectory(destino)) return destino.resolve(origen.getFileName());
        return destino;
    }

    // ------------------------------------------------------------------ leer

    /** cat archivo...  -  muestra archivos. Sin archivos, copia su entrada (útil en tuberías). */
    public static int cat(List<String> args, Sesion s, BufferedReader in, PrintStream out) throws IOException {
        if (args.size() < 2) {
            String linea;
            while ((linea = in.readLine()) != null) out.println(linea);
            return 0;
        }
        for (String nombre : args.subList(1, args.size())) {
            Path p = s.resolver(nombre);
            if (!Files.exists(p)) throw new NoSuchFileException(p.toString());
            if (Files.isDirectory(p)) throw new IllegalArgumentException("'" + p + "' es una carpeta, no un archivo.");
            for (String linea : leerLineas(p)) out.println(linea);
        }
        return 0;
    }

    /**
     * Lee un archivo de texto. Primero intenta UTF-8; si el archivo no lo es
     * (por ejemplo, guardado por el Bloc de notas antiguo), usa windows-1252.
     */
    public static List<String> leerLineas(Path p) throws IOException {
        byte[] bytes = Files.readAllBytes(p);
        String texto;
        try {
            texto = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            texto = new String(bytes, Charset.forName("windows-1252"));
        }
        if (!texto.isEmpty() && texto.charAt(0) == 0xFEFF) texto = texto.substring(1);   // marca BOM
        if (texto.isEmpty()) return List.of();
        List<String> lineas = new ArrayList<>(Arrays.asList(texto.split("\r?\n", -1)));
        if (lineas.get(lineas.size() - 1).isEmpty()) lineas.remove(lineas.size() - 1);  // salto final
        return lineas;
    }
}
