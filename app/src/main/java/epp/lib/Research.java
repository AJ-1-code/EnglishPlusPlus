package epp.lib;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.ServiceLoader;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/**
 * "english research Thing.java" compiles a Java library and installs it, so any EPP program
 * can then write "cite thing." from any folder. A ready-made .jar can be installed too.
 */
public final class Research {

    private Research() {}

    private static final String SERVICE_FILE = "META-INF/services/epp.lib.EppLibrary";
    private static final Pattern CLASS_DECL = Pattern.compile("public\\s+(?:(?:final|abstract)\\s+)*class\\s+(\\w+)");
    private static final Pattern PACKAGE_DECL = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");

    /** @return a process exit code */
    public static int run(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: english research <Library>.java   (a Java library, or a library .jar)");
            System.err.println("       english research <name>.epp       (an EPP library)");
            System.err.println("       english research <name>.dialect   (a dialect)");
            return 1;
        }

        Path file = Path.of(args[0]);
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);

        if (!Files.isRegularFile(file)) {
            System.err.println("FileError: I couldn't find '" + args[0] + "'.");
            return 1;
        }

        try {
            if (name.endsWith(".java")) return installSource(file);
            if (name.endsWith(".jar")) return installJar(file);
            if (name.endsWith(".epp")) return installEppLibrary(file);
            if (name.endsWith(".dialect")) return installDialect(file);
        } catch (IOException e) {
            System.err.println("ResearchError: " + e.getMessage());
            return 1;
        }

        System.err.println("ResearchError: I can only install .java, .jar, .epp and .dialect files.");
        return 1;
    }

    private static int installSource(Path file) throws IOException {
        String source = Files.readString(file, StandardCharsets.UTF_8);

        Matcher declared = CLASS_DECL.matcher(source);
        if (!declared.find()) {
            System.err.println("ResearchError: '" + file.getFileName() + "' has no public class.");
            return 1;
        }

        Matcher pkg = PACKAGE_DECL.matcher(source);
        String path = (pkg.find() ? pkg.group(1).replace('.', '/') + "/" : "") + declared.group(1) + ".java";

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            System.err.println("ResearchError: compiling a .java file needs a JDK, but EPP is running on a JRE.");
            System.err.println("  Install a JDK, or compile the library yourself and run: english research <Library>.jar");
            return 1;
        }

        Path out = Files.createTempDirectory("epp-research");

        try {
            DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();

            try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
                files.setLocation(StandardLocation.CLASS_OUTPUT, List.of(out.toFile()));

                List<String> options = List.of("-proc:none", "-cp", eppClasspath());
                boolean ok = compiler.getTask(null, files, diagnostics, options, null,
                    List.of(new InMemorySource(path, source))).call();

                if (!ok) {
                    System.err.println("ResearchError: '" + file.getFileName() + "' did not compile:");
                    for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
                        if (d.getKind() == Diagnostic.Kind.ERROR) {
                            System.err.println("  line " + d.getLineNumber() + ": " + d.getMessage(Locale.ROOT));
                        }
                    }
                    return 1;
                }
            }

            List<Path> classFiles;
            try (Stream<Path> walk = Files.walk(out)) {
                classFiles = walk.filter(p -> p.toString().endsWith(".class")).toList();
            }

            List<EppLibrary> libraries = new ArrayList<>();
            List<String> classNames = new ArrayList<>();

            try (URLClassLoader loader = new URLClassLoader(new URL[] {out.toUri().toURL()}, Research.class.getClassLoader())) {
                for (Path classFile : classFiles) {
                    String className = out.relativize(classFile).toString()
                        .replace(java.io.File.separatorChar, '.').replaceAll("\\.class$", "");
                    Class<?> type = Class.forName(className, false, loader);

                    if (EppLibrary.class.isAssignableFrom(type)
                            && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
                        libraries.add(instantiate(type));
                        classNames.add(className);
                    }
                }

                if (libraries.isEmpty()) {
                    System.err.println("ResearchError: '" + file.getFileName() + "' has no class that extends EppLibrary.");
                    return 1;
                }

                String installedName = checkLibraries(libraries, file);
                if (installedName == null) return 1;

                Path target = LibraryLoader.libsDir().resolve(installedName + ".jar");
                Files.createDirectories(target.getParent());
                writeJar(out, classFiles, classNames, target);

                report(libraries, target);
            } catch (ReflectiveOperationException | LinkageError e) {
                System.err.println("ResearchError: couldn't load the compiled library: " + e);
                return 1;
            }

            return 0;

        } finally {
            deleteTree(out);
        }
    }

    /** Installs an EPP library so every program can cite it, from any folder. */
    private static int installEppLibrary(Path file) throws IOException {
        String id = file.getFileName().toString().replaceAll("(?i)\\.epp$", "").toLowerCase(Locale.ROOT);

        if (!id.matches("[a-z][a-z0-9]*")) {
            System.err.println("ResearchError: the library name '" + id + "' must be lowercase letters and digits, starting with a letter,");
            System.err.println("  because that is what a program writes after 'cite'. Rename the file.");
            return 1;
        }
        if (epp.reader.Lexer.isReservedWord(id) || LibraryLoader.builtinIds().contains(id)) {
            System.err.println("ResearchError: '" + id + "' is already a word or a built-in library, so it can't be used as a library name.");
            return 1;
        }

        // Make sure it is a valid library before installing it.
        try {
            new Frontend(new LibraryLoader()).compileLibrary(file);
        } catch (epp.errors.EppError e) {
            if (!"CiteError".equals(e.getErrorType())) {
                System.err.println("ResearchError: '" + file.getFileName() + "' is not a valid EPP library:");
                e.printReport();
                return 1;
            }
            System.err.println("Note: '" + file.getFileName() + "' cites a library that isn't installed yet: " + e.getMessage());
            System.err.println("  Installing it anyway; install that library too before using this one.");
        }

        Path target = LibraryLoader.modulesDir().resolve(id + ".epp");
        Files.createDirectories(target.getParent());
        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);

        System.out.println("Installed EPP library '" + id + "'.");
        System.out.println("  Use it from any program with: cite " + id + ".");
        System.out.println("  Stored at " + target);
        return 0;
    }

    /** Installs a dialect so any program can say "set dialect to <name>." */
    private static int installDialect(Path file) throws IOException {
        String id = file.getFileName().toString().replaceAll("(?i)\\.dialect$", "").toLowerCase(Locale.ROOT);

        if (!id.matches("[a-z][a-z0-9]*") || id.equals("forms")) {
            System.err.println("ResearchError: '" + id + "' can't be a dialect name: use lowercase letters and digits, starting with a letter.");
            return 1;
        }

        try {
            epp.reader.Vocabulary.parse(Files.readString(file, StandardCharsets.UTF_8), file.getFileName().toString(), false);
        } catch (epp.reader.Vocabulary.VocabularyException e) {
            System.err.println("ResearchError: the dialect is invalid: " + e.getMessage());
            return 1;
        }

        Path target = LibraryLoader.dialectsDir().resolve(id + ".dialect");
        Files.createDirectories(target.getParent());
        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);

        System.out.println("Installed dialect '" + id + "'.");
        System.out.println("  Use it from any program with: set dialect to " + id + ".");
        System.out.println("  Stored at " + target);
        return 0;
    }

    private static int installJar(Path file) throws IOException {
        List<EppLibrary> libraries = new ArrayList<>();

        try (URLClassLoader loader = new URLClassLoader(new URL[] {file.toUri().toURL()}, Research.class.getClassLoader())) {
            try {
                for (EppLibrary lib : ServiceLoader.load(EppLibrary.class, loader)) {
                    // The service loader also reports the built-in libraries via the parent loader; skip those.
                    if (lib.getClass().getClassLoader() == loader) libraries.add(lib);
                }
            } catch (java.util.ServiceConfigurationError e) {
                System.err.println("ResearchError: '" + file.getFileName() + "' lists a library class that can't be loaded: " + e.getMessage());
                return 1;
            }

            if (libraries.isEmpty()) {
                System.err.println("ResearchError: '" + file.getFileName() + "' has no libraries registered in " + SERVICE_FILE + ".");
                return 1;
            }

            String installedName = checkLibraries(libraries, file);
            if (installedName == null) return 1;

            Path target = LibraryLoader.libsDir().resolve(installedName + ".jar");
            Files.createDirectories(target.getParent());
            Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);

            report(libraries, target);
            return 0;
        }
    }

    /** Validates each library; returns the name to give the installed jar, or null after printing a problem. */
    private static String checkLibraries(List<EppLibrary> libraries, Path source) {
        var builtin = LibraryLoader.builtinIds();

        for (EppLibrary lib : libraries) {
            try {
                Library described = LibraryLoader.describeChecked(lib);

                if (builtin.contains(described.id())) {
                    System.err.println("ResearchError: '" + described.id() + "' is a built-in library, so it can't be replaced.");
                    System.err.println("  Give your library a different id().");
                    return null;
                }
            } catch (LibraryException e) {
                System.err.println("ResearchError: the library in '" + source.getFileName() + "' is invalid: " + e.getMessage());
                return null;
            } catch (RuntimeException e) {
                System.err.println("ResearchError: the library in '" + source.getFileName() + "' failed while registering: " + e);
                return null;
            }
        }

        return libraries.size() == 1
            ? libraries.get(0).id()
            : source.getFileName().toString().replaceAll("(?i)\\.(java|jar)$", "").toLowerCase(Locale.ROOT);
    }

    private static void report(List<EppLibrary> libraries, Path target) {
        for (EppLibrary lib : libraries) {
            Library described = LibraryLoader.describeChecked(lib);
            int syntax = described.operands().size() + described.verbs().size() + described.statements().size();
            System.out.println("Installed library '" + described.id() + "' ("
                + described.functions().size() + " functions, " + described.constants().size() + " constants, "
                + syntax + " syntax forms).");
            System.out.println("  Use it from any program with: cite " + described.id() + ".");
        }
        System.out.println("  Stored at " + target);
    }

    private static EppLibrary instantiate(Class<?> type) throws ReflectiveOperationException {
        return (EppLibrary) type.getDeclaredConstructor().newInstance();
    }

    private static void writeJar(Path classRoot, List<Path> classFiles, List<String> libraryClasses, Path target) throws IOException {
        try (OutputStream raw = Files.newOutputStream(target); JarOutputStream jar = new JarOutputStream(raw)) {
            for (Path classFile : classFiles) {
                jar.putNextEntry(new JarEntry(classRoot.relativize(classFile).toString().replace('\\', '/')));
                Files.copy(classFile, jar);
                jar.closeEntry();
            }

            jar.putNextEntry(new JarEntry(SERVICE_FILE));
            jar.write(String.join("\n", libraryClasses).concat("\n").getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
        }
    }

    /** The jar (or class folder) EPP itself is running from, so libraries can compile against it. */
    private static String eppClasspath() {
        try {
            return Path.of(Research.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        } catch (Exception e) {
            return System.getProperty("java.class.path");
        }
    }

    private static void deleteTree(Path root) {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // A leftover temp folder is harmless.
        }
    }

    /** Java source held in memory, named after the class inside it rather than after the file on disk. */
    private static final class InMemorySource extends SimpleJavaFileObject {
        private final String source;

        InMemorySource(String path, String source) {
            super(URI.create("string:///" + path), Kind.SOURCE);
            this.source = source;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return source;
        }

        @Override
        public boolean isNameCompatible(String simpleName, Kind kind) {
            return true;
        }
    }
}
