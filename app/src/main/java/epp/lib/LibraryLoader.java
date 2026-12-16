package epp.lib;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.TreeSet;

/**
 * Finds Java libraries: the ones built into EPP, and the jars that "research" installed
 * into the libs folder. Libraries are discovered with the standard ServiceLoader mechanism.
 */
public final class LibraryLoader {

    /**
     * The folder that holds installed libraries, modules and dialects: $EPP_HOME if set; otherwise the folder
     * english.jar is in (C:\EnglishPlusPlus after an install); otherwise ~/.epp (when running from an IDE).
     */
    private static Path baseDir() {
        String home = System.getenv("EPP_HOME");
        if (home != null && !home.isBlank()) return Path.of(home);

        Path jarFolder = jarFolder();
        if (jarFolder != null) return jarFolder;

        return Path.of(System.getProperty("user.home"), ".epp");
    }

    private static Path jarFolder() {
        try {
            Path source = Path.of(LibraryLoader.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isRegularFile(source) && source.getFileName().toString().toLowerCase().endsWith(".jar")) {
                return source.toAbsolutePath().getParent();
            }
        } catch (Exception ignored) {
            // Not running from a jar: fall back to the user's folder.
        }
        return null;
    }

    /** Where "research" installs Java libraries: ~/.epp/libs, or $EPP_HOME/libs when that is set. */
    public static Path libsDir() {
        return baseDir().resolve("libs");
    }

    /** Where "research" installs dialects (.dialect files): ~/.epp/dialects, or $EPP_HOME/dialects. */
    public static Path dialectsDir() {
        return baseDir().resolve("dialects");
    }

    /** Where "research" installs EPP libraries (.epp files): ~/.epp/modules, or $EPP_HOME/modules. */
    public static Path modulesDir() {
        return baseDir().resolve("modules");
    }

    private final Map<String, Library> described = new LinkedHashMap<>();
    private final Map<String, String> problems = new LinkedHashMap<>();
    private boolean discovered = false;

    /** The described library for this id, or null if there is no such library. */
    public Library find(String id) {
        discover();
        return described.get(id);
    }

    /** Why a library jar could not be used, keyed by jar name. Empty when everything loaded. */
    public Map<String, String> problems() {
        discover();
        return problems;
    }

    public List<String> ids() {
        discover();
        return new ArrayList<>(new TreeSet<>(described.keySet()));
    }

    /** Ids of libraries that provide this word as a function or constant. */
    public List<String> providersOf(String word) {
        discover();
        List<String> result = new ArrayList<>();
        for (Library lib : described.values()) {
            if (lib.functions().containsKey(word) || lib.constants().containsKey(word)) {
                result.add(lib.id());
            }
        }
        return result;
    }

    private void discover() {
        if (discovered) return;
        discovered = true;

        scan(ServiceLoader.load(EppLibrary.class, LibraryLoader.class.getClassLoader()), "built-in");

        Path dir = libsDir();
        if (!Files.isDirectory(dir)) return;

        try (DirectoryStream<Path> jars = Files.newDirectoryStream(dir, "*.jar")) {
            for (Path jar : jars) {
                try {
                    // The loader stays open for the life of the program: library classes are loaded lazily.
                    URLClassLoader loader = new URLClassLoader(
                        new URL[] {jar.toUri().toURL()}, LibraryLoader.class.getClassLoader());
                    scan(ServiceLoader.load(EppLibrary.class, loader), jar.getFileName().toString());
                } catch (IOException | ServiceConfigurationError e) {
                    problems.put(jar.getFileName().toString(), String.valueOf(e.getMessage()));
                }
            }
        } catch (IOException e) {
            problems.put(dir.toString(), String.valueOf(e.getMessage()));
        }
    }

    private void scan(ServiceLoader<EppLibrary> services, String origin) {
        Iterator<EppLibrary> it = services.iterator();

        // A broken provider throws from hasNext()/next(); the iterator moves past it on the next call.
        for (int guard = 0; guard < 1000; guard++) {
            EppLibrary lib;

            try {
                if (!it.hasNext()) break;
                lib = it.next();
            } catch (ServiceConfigurationError | RuntimeException e) {
                problems.put(origin, String.valueOf(e.getMessage()));
                continue;
            }

            try {
                register(lib);
            } catch (LibraryException | LinkageError e) {
                problems.put(origin + " (" + lib.getClass().getName() + ")", String.valueOf(e.getMessage()));
            } catch (RuntimeException e) {
                problems.put(origin + " (" + lib.getClass().getName() + ")", "register() threw " + e);
            }
        }
    }

    private void register(EppLibrary lib) {
        Library description = describeChecked(lib);

        // The same class reachable twice (installed jars see the built-ins through their parent loader) is fine.
        described.putIfAbsent(description.id(), description);
    }

    /** Runs a library's register method and checks the result. Used on load and by "research". */
    public static Library describeChecked(EppLibrary lib) {
        String id = lib.id();

        if (id == null || !id.matches("[a-z][a-z0-9]*")) {
            throw new LibraryException("Library id '" + id + "' must be lowercase letters and digits, starting with a letter.");
        }
        if (epp.reader.Lexer.isReservedWord(id)) {
            throw new LibraryException("Library id '" + id + "' is already a word in EPP.");
        }

        Library description = new Library(id);
        lib.describe(description);
        return description;
    }

    /** Ids of the libraries that ship inside EPP itself. */
    public static java.util.Set<String> builtinIds() {
        java.util.Set<String> ids = new TreeSet<>();
        for (EppLibrary lib : ServiceLoader.load(EppLibrary.class, LibraryLoader.class.getClassLoader())) {
            ids.add(lib.id());
        }
        return ids;
    }
}
