package epp.lib;

import epp.ast.Stmt;
import epp.errors.EppError;
import epp.reader.Lexer.Vocabulary;
import epp.reader.Lexer;
import epp.reader.Parser;
import epp.runtime.Guts.Module;
import epp.token.Token.TokenType;
import epp.token.Token;
import epp.value.EppValue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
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

public class Loading {
    // everything to do with cite and research. mostly file paths TODO allow loading from more than just files in modules, and relative paths.
    public static final class CiteScanner {
        private CiteScanner() {
        }

        public static final class Cite {
            private final Token name;
            private final Token alias;

            public Cite(Token name, Token alias) {
                this.name = name;
                this.alias = alias;
            }

            public Token name() {
                return name;
            }

            public Token alias() {
                return alias;
            }
        }

        public static final class Result {
            private final List<Cite> cites;
            private final int end;
            private final Token dialect;

            public Result(List<Cite> cites, int end, Token dialect) {
                this.cites = cites;
                this.end = end;
                this.dialect = dialect;
            }

            public List<Cite> cites() {
                return cites;
            }

            public int end() {
                return end;
            }

            public Token dialect() {
                return dialect;
            }
        }

        public static Token findDialect(Token[] tokens, String[] sourceLines) {
            if (tokens.length < 2 || tokens[0].type != TokenType.SET || !tokens[1].value.equals("dialect")) {
                return null;
            }

            if (tokens.length >= 5 && tokens[2].type == TokenType.TO && tokens[3].isWord && tokens[4].type == TokenType.PERIOD) {
                return tokens[3];
            }

            throw new EppError("SyntaxError", tokens[1], sourceLines, "A dialect sentence should look like: set dialect to pirate.", "Name the dialect after 'to', and end with a period.");
        }

        public static Result scan(Token[] tokens, String[] sourceLines) {
            List<Cite> cites = new ArrayList<>();
            Token dialect = findDialect(tokens, sourceLines);
            int pos;

            if (dialect == null) {
                pos = 0;
            } else {
                pos = 5;
            }

            while (tokens[pos].type == TokenType.CITE) {
                pos++;

                while (true) {
                    Token name = tokens[pos];

                    if (name.type != TokenType.IDENTIFIER && name.type != TokenType.EXT) {
                        String complaint;

                        if (name.type == TokenType.PERIOD || name.type == TokenType.EOF) {
                            complaint = "Expected the name of a library after 'cite'.";
                        } else {
                            complaint = "'" + name.value + "' can't be used as a library name here.";
                        }

                        throw new EppError("GrammarError", name, sourceLines, complaint, "Write something like: cite math.");
                    }

                    pos++;
                    Token alias = null;
                    Token next = tokens[pos];

                    if (next.isWord && next.value.equals("as")) {
                        alias = tokens[pos + 1];

                        if (alias.type != TokenType.IDENTIFIER && alias.type != TokenType.EXT) {
                            throw new EppError("GrammarError", alias, sourceLines, "Expected a short name after 'as'.", "Write something like: cite " + name.value + " as " + name.value.charAt(0) + ".");
                        }

                        pos += 2;
                        next = tokens[pos];
                    }

                    cites.add(new Cite(name, alias));

                    if (next.type == TokenType.COMMA) {
                        pos++;

                        if (tokens[pos].type == TokenType.AND) {
                            pos++;
                        }
                    } else if (next.type == TokenType.AND) {
                        pos++;
                    } else if (next.type == TokenType.PERIOD) {
                        pos++;
                        break;
                    } else {
                        Token culprit;

                        if (next.type == TokenType.EOF || next.newlineBefore) {
                            culprit = name;
                        } else {
                            culprit = next;
                        }

                        throw new EppError("PunctuationError", culprit, sourceLines, "A 'cite' sentence needs to end with a period.", "Write something like: cite math, dictionaries, and graphics.");
                    }
                }
            }

            return new Result(cites, pos, dialect);
        }
    }

    public static final class Dialects {
        private Dialects() {
        }

        private static final List<String> BUILT_IN = List.of("code", "pirate");

        public static Vocabulary find(String name, Path directory) throws IOException {
            for (Path folder : List.of(directory, LibraryLoader.dialectsDir())) {
                Path file = folder.resolve(name + ".dialect");

                if (Files.isRegularFile(file)) {
                    return Vocabulary.parse(Files.readString(file, StandardCharsets.UTF_8), file.getFileName().toString(), false);
                }
            }

            if (BUILT_IN.contains(name)) {
                try (InputStream in = Dialects.class.getResourceAsStream("/epp/dialects/" + name + ".dialect")) {
                    if (in != null) {
                        return Vocabulary.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), name + ".dialect", false);
                    }
                }
            }

            return null;
        }

        public static List<String> available(Path directory) {
            TreeSet<String> names = new TreeSet<>(BUILT_IN);

            for (Path folder : List.of(directory, LibraryLoader.dialectsDir())) {
                if (!Files.isDirectory(folder)) {
                    continue;
                }

                try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.dialect")) {
                    for (Path file : files) {
                        String fileName = file.getFileName().toString();

                        names.add(fileName.substring(0, fileName.length() - ".dialect".length()));
                    }
                } catch (IOException ignored) {
                }
            }

            return List.copyOf(names);
        }
    }

    public static final class Frontend {
        private final LibraryLoader javaLibraries;
        private final Map<Path, Module> parsed = new HashMap<>();
        private final List<Path> loadingPaths = new ArrayList<>();
        private final List<String> loadingNames = new ArrayList<>();

        public Frontend(LibraryLoader javaLibraries) {
            this.javaLibraries = javaLibraries;
        }

        public Module compileMain(String code, Path file) {
            return compile(code, file, baseName(file), true);
        }

        public Module compileLibrary(Path file) throws IOException {
            String code = Files.readString(file, StandardCharsets.UTF_8);

            return compile(code, file, baseName(file), false);
        }

        private Module compile(String code, Path file, String name, boolean main) {
            Path canonical;

            if (file == null) {
                canonical = null;
            } else {
                canonical = file.toAbsolutePath().normalize();
            }

            if (canonical != null) {
                loadingPaths.add(canonical);
                loadingNames.add(name);
            }

            try {
                return compileBody(code, canonical, name, main);
            } catch (EppError e) {
                if (!main && canonical != null) {
                    e.inFile(canonical.getFileName().toString());
                }

                throw e;
            } finally {
                if (canonical != null) {
                    loadingPaths.remove(loadingPaths.size() - 1);
                    loadingNames.remove(loadingNames.size() - 1);
                }
            }
        }

        private Module compileBody(String code, Path file, String name, boolean main) {
            Path directory;

            if (file == null || file.getParent() == null) {
                directory = Path.of(".").toAbsolutePath().normalize();
            } else {
                directory = file.getParent();
            }

            Vocabulary vocabulary = Vocabulary.core();
            Lexer first = new Lexer(code, Set.of(), vocabulary);
            Token dialect = CiteScanner.findDialect(first.tokenizeFirstSentence(), first.getSourceLines());

            if (dialect != null) {
                vocabulary = vocabulary.plus(loadDialect(dialect, directory, first.getSourceLines()));
            }

            Lexer lexer = new Lexer(code, Set.of(), vocabulary);

            if (dialect != null) {
                lexer.setPreludeLines(dialect.line);
            }

            Token[] tokens = lexer.tokenize();
            String[] lines = lexer.getSourceLines();
            Syntax syntax = new Syntax(javaLibraries::providersOf);
            List<Stmt> cites = new ArrayList<>();

            for (CiteScanner.Cite cite : CiteScanner.scan(tokens, lines).cites()) {
                Token cited = cite.name();
                String alias;

                if (cite.alias() == null) {
                    alias = null;
                } else {
                    alias = cite.alias().value;
                }

                if (syntax.has(cited.value)) {
                    try {
                        syntax.addAlias(cited.value, alias);
                    } catch (LibraryException e) {
                        throw new EppError("CiteError", cited, lines, e.getMessage(), "Use a different alias.");
                    }

                    continue;
                }

                Library library = javaLibraries.find(cited.value);
                Path libraryFile = findLibraryFile(cited.value, directory);

                if (library != null && libraryFile != null && LibraryLoader.builtinIds().contains(cited.value) && !sharesAnything(libraryFile)) {
                    libraryFile = null;
                }

                if (library != null && libraryFile != null) {
                    throw new EppError("CiteError", cited, lines, "'" + cited.value + "' is both a Java library and an EPP file (" + libraryFile + "), so I can't tell which you mean.", "Rename the EPP file.");
                }

                try {
                    if (library != null) {
                        syntax.add(library, alias);
                    } else if (libraryFile != null) {
                        String sourceName;

                        if (main) {
                            sourceName = null;
                        } else {
                            sourceName = file.getFileName().toString();
                        }

                        Module module = loadLibrary(libraryFile, cited, lines, sourceName);

                        syntax.add(module, alias);
                        cites.add(new Stmt.Cite(cited, module));
                    } else {
                        throw new EppError("CiteError", cited, lines, "I couldn't find a library called '" + cited.value + "'.", "Java libraries: " + String.join(", ", javaLibraries.ids()) + ". EPP libraries are files like '" + cited.value + ".epp' next to your program or in " + LibraryLoader.modulesDir() + ". Install a Java library with: english research <file>.java" + describeProblems());
                    }
                } catch (LibraryException e) {
                    throw new EppError("CiteError", cited, lines, e.getMessage(), "Cite only one of the libraries that clash.");
                }
            }

            if (!syntax.keywords().isEmpty()) {
                lexer = new Lexer(code, syntax.keywords(), vocabulary);

                if (dialect != null) {
                    lexer.setPreludeLines(dialect.line);
                }

                tokens = lexer.tokenize();
                lines = lexer.getSourceLines();
            }

            Parser parser = new Parser(tokens, lines, syntax, name);
            Stmt.Block body = parser.parseProgram();
            List<Stmt> statements = new ArrayList<>(cites);

            statements.addAll(body.statements());
            Stmt.Block program = new Stmt.Block(body.at(), statements, false);

            return new Module(name, file, main, lines, program, parser.functions(), parser.sharedFunctions(), parser.sharedClasses(), parser.sharedConstants());
        }

        private Vocabulary loadDialect(Token name, Path directory, String[] lines) {
            try {
                Vocabulary dialect = Dialects.find(name.value, directory);

                if (dialect == null) {
                    throw new EppError("DialectError", name, lines, "I don't know a dialect called '" + name.value + "'.", "Available dialects: " + String.join(", ", Dialects.available(directory)) + ". Install your own with: english research <name>.dialect");
                }

                return dialect;
            } catch (Vocabulary.VocabularyException e) {
                throw new EppError("DialectError", name, lines, "The dialect '" + name.value + "' has a problem: " + e.getMessage(), "Each line of a dialect file looks like: equals = be");
            } catch (IOException e) {
                throw new EppError("DialectError", name, lines, "I couldn't read the dialect '" + name.value + "': " + e.getMessage(), "Check the file's permissions.");
            }
        }

        private Module loadLibrary(Path file, Token cited, String[] citingLines, String citingFile) {
            Path canonical = file.toAbsolutePath().normalize();
            int cycleStart = loadingPaths.indexOf(canonical);

            if (cycleStart >= 0) {
                List<String> chain = new ArrayList<>(loadingNames.subList(cycleStart, loadingNames.size()));

                chain.add(cited.value);

                throw new EppError("CiteError", cited, citingLines, "Circular cite: " + String.join(" cites ", chain) + ".", "Libraries can't cite each other in a circle. Move what they share into a third library.");
            }

            Module existing = parsed.get(canonical);

            if (existing != null) {
                return existing;
            }

            String code;

            try {
                code = Files.readString(canonical, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new EppError("CiteError", cited, citingLines, "I found '" + canonical + "' but couldn't read it: " + e.getMessage(), "Check the file's permissions.");
            }

            Module module;

            try {
                module = compile(code, canonical, cited.value, false);
            } catch (EppError e) {
                String where;

                if (citingFile != null) {
                    where = " of " + citingFile;
                } else {
                    where = "";
                }

                throw e.addContext("while loading library '" + cited.value + "', cited on line " + cited.line + where);
            }

            parsed.put(canonical, module);

            return module;
        }

        private static Path findLibraryFile(String name, Path directory) {
            for (Path folder : List.of(directory, LibraryLoader.modulesDir())) {
                Path candidate = folder.resolve(name + ".epp");

                if (Files.isRegularFile(candidate)) {
                    return candidate;
                }
            }

            return null;
        }

        private static boolean sharesAnything(Path file) {
            // so your program called lists.epp doesnt fight the lists library
            // TODO kinda works.
            try {
                return Files.readString(file, StandardCharsets.UTF_8).lines().anyMatch(line -> line.strip().toLowerCase(Locale.ROOT).startsWith("share "));
            } catch (IOException e) {
                return true;
            }
        }

        private static String baseName(Path file) {
            if (file == null) {
                return "main";
            }

            String name = file.getFileName().toString();
            int dot = name.lastIndexOf('.');
            String base;

            if (dot > 0) {
                base = name.substring(0, dot);
            } else {
                base = name;
            }

            return base.toLowerCase(Locale.ROOT);
        }

        private String describeProblems() {
            if (javaLibraries.problems().isEmpty()) {
                return "";
            }

            StringBuilder text = new StringBuilder(" Some installed libraries could not be loaded:");

            javaLibraries.problems().forEach((origin, why) -> text.append(" [").append(origin).append(": ").append(why).append("]"));

            return text.toString();
        }
    }

    public static final class FunctionRef {
        private final String name;
        private final int arity;
        private final NativeFunction body;
        private Stmt.MethodDef definition;
        private Module module;

        FunctionRef(String name, int arity, NativeFunction body) {
            this.name = name;
            this.arity = arity;
            this.body = body;
        }

        public static FunctionRef forEpp(String name, int arity) {
            return new FunctionRef(name, arity, null);
        }

        public boolean isEpp() {
            return body == null;
        }

        public Stmt.MethodDef definition() {
            return definition;
        }

        public void setDefinition(Stmt.MethodDef definition) {
            this.definition = definition;
        }

        public Module module() {
            return module;
        }

        public void setModule(Module module) {
            this.module = module;
        }

        public String name() {
            return name;
        }

        public int arity() {
            return arity;
        }

        public EppValue invoke(Call call) {
            if (body == null) {
                throw new IllegalStateException("'" + name + "' is written in EPP");
            }

            return body.apply(call);
        }
    }

    public static final class LibraryLoader {
        private static Path baseDir() {
            String home = System.getenv("EPP_HOME");

            if (home != null && !home.isBlank()) {
                return Path.of(home);
            }

            Path jarFolder = jarFolder();

            if (jarFolder != null) {
                return jarFolder;
            }

            return Path.of(System.getProperty("user.home"), ".epp");
        }

        private static Path jarFolder() {
            try {
                Path source = Path.of(LibraryLoader.class.getProtectionDomain().getCodeSource().getLocation().toURI());

                if (Files.isRegularFile(source) && source.getFileName().toString().toLowerCase().endsWith(".jar")) {
                    return source.toAbsolutePath().getParent();
                }
            } catch (Exception ignored) {
            }

            return null;
        }

        public static Path libsDir() {
            return baseDir().resolve("libs");
        }

        public static Path dialectsDir() {
            return baseDir().resolve("dialects");
        }

        public static Path modulesDir() {
            return baseDir().resolve("modules");
        }

        private final Map<String, Library> described = new LinkedHashMap<>();
        private final Map<String, String> problems = new LinkedHashMap<>();
        private boolean discovered = false;

        public Library find(String id) {
            discover();
            return described.get(id);
        }

        public Map<String, String> problems() {
            discover();
            return problems;
        }

        public List<String> ids() {
            discover();
            return new ArrayList<>(new TreeSet<>(described.keySet()));
        }

        public List<String> providersOf(String word) {
            discover();
            List<String> result = new ArrayList<>();

            for (Library lib : described.values()) {
                if (lib.functions().containsKey(word) || lib.constants().containsKey(word) || lib.operands().containsKey(word) || lib.collections().containsKey(word) || lib.shapes().containsKey(word)) {
                    result.add(lib.id());
                }
            }

            return result;
        }

        private void discover() {
            if (discovered) {
                return;
            }

            discovered = true;
            scan(ServiceLoader.load(EppLibrary.class, LibraryLoader.class.getClassLoader()), "built-in");
            Path dir = libsDir();

            if (!Files.isDirectory(dir)) {
                return;
            }

            try (DirectoryStream<Path> jars = Files.newDirectoryStream(dir, "*.jar")) {
                for (Path jar : jars) {
                    try {
                        URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, LibraryLoader.class.getClassLoader());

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

            for (int guard = 0; guard < 1000; guard++) {
                EppLibrary lib;

                try {
                    if (!it.hasNext()) {
                        break;
                    }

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

            described.putIfAbsent(description.id(), description);
        }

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

        public static java.util.Set<String> builtinIds() {
            java.util.Set<String> ids = new TreeSet<>();

            for (EppLibrary lib : ServiceLoader.load(EppLibrary.class, LibraryLoader.class.getClassLoader())) {
                ids.add(lib.id());
            }

            return ids;
        }
    }

    public static final class Research {
        private Research() {
        }

        private static final String SERVICE_FILE = "META-INF/services/epp.lib.EppLibrary";
        private static final Pattern CLASS_DECL = Pattern.compile("public\\s+(?:(?:final|abstract)\\s+)*class\\s+(\\w+)");
        private static final Pattern PACKAGE_DECL = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");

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
                if (name.endsWith(".java")) {
                    return installSource(file);
                }

                if (name.endsWith(".jar")) {
                    return installJar(file);
                }

                if (name.endsWith(".epp")) {
                    return installEppLibrary(file);
                }

                if (name.endsWith(".dialect")) {
                    return installDialect(file);
                }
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
            String folder2;

            if (pkg.find()) {
                folder2 = pkg.group(1).replace('.', '/') + "/";
            } else {
                folder2 = "";
            }

            String path = folder2 + declared.group(1) + ".java";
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
                    boolean ok = compiler.getTask(null, files, diagnostics, options, null, List.of(new InMemorySource(path, source))).call();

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
                        String className = out.relativize(classFile).toString().replace(java.io.File.separatorChar, '.').replaceAll("\\.class$", "");
                        Class<?> type = Class.forName(className, false, loader);

                        if (EppLibrary.class.isAssignableFrom(type) && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())) {
                            libraries.add(instantiate(type));
                            classNames.add(className);
                        }
                    }

                    if (libraries.isEmpty()) {
                        System.err.println("ResearchError: '" + file.getFileName() + "' has no class that extends EppLibrary.");
                        return 1;
                    }

                    String installedName = checkLibraries(libraries, file);

                    if (installedName == null) {
                        return 1;
                    }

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

        private static int installDialect(Path file) throws IOException {
            String id = file.getFileName().toString().replaceAll("(?i)\\.dialect$", "").toLowerCase(Locale.ROOT);

            if (!id.matches("[a-z][a-z0-9]*") || id.equals("forms")) {
                System.err.println("ResearchError: '" + id + "' can't be a dialect name: use lowercase letters and digits, starting with a letter.");
                return 1;
            }

            try {
                epp.reader.Lexer.Vocabulary.parse(Files.readString(file, StandardCharsets.UTF_8), file.getFileName().toString(), false);
            } catch (epp.reader.Lexer.Vocabulary.VocabularyException e) {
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
                        if (lib.getClass().getClassLoader() == loader) {
                            libraries.add(lib);
                        }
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

                if (installedName == null) {
                    return 1;
                }

                Path target = LibraryLoader.libsDir().resolve(installedName + ".jar");

                Files.createDirectories(target.getParent());
                Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
                report(libraries, target);

                return 0;
            }
        }

        private static String checkLibraries(List<EppLibrary> libraries, Path source) {
            java.util.Set<String> builtin = LibraryLoader.builtinIds();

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

            if (libraries.size() == 1) {
                return libraries.get(0).id();
            } else {
                return source.getFileName().toString().replaceAll("(?i)\\.(java|jar)$", "").toLowerCase(Locale.ROOT);
            }
        }

        private static void report(List<EppLibrary> libraries, Path target) {
            for (EppLibrary lib : libraries) {
                Library described = LibraryLoader.describeChecked(lib);
                int syntax = described.operands().size() + described.verbs().size() + described.statements().size();

                System.out.println("Installed library '" + described.id() + "' (" + described.functions().size() + " functions, " + described.constants().size() + " constants, " + syntax + " syntax forms).");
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
            }
        }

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

    public static final class Syntax {
        public static final class Binding {
            private final String library;
            private final FunctionRef function;
            private final EppValue constant;
            private final OperandParser operand;

            public Binding(String library, FunctionRef function, EppValue constant, OperandParser operand) {
                this.library = library;
                this.function = function;
                this.constant = constant;
                this.operand = operand;
            }

            public String library() {
                return library;
            }

            public FunctionRef function() {
                return function;
            }

            public EppValue constant() {
                return constant;
            }

            public OperandParser operand() {
                return operand;
            }
        }

        public static final class Hook<P> {
            private final String library;
            private final P parser;

            public Hook(String library, P parser) {
                this.library = library;
                this.parser = parser;
            }

            public String library() {
                return library;
            }

            public P parser() {
                return parser;
            }
        }

        private final Map<String, Binding> bindings = new HashMap<>();
        private final Set<String> libraries = new HashSet<>();
        private final Set<String> keywords = new HashSet<>();
        private final Set<String> bindingWords = new HashSet<>();
        private final Map<String, Hook<VerbParser>> verbs = new HashMap<>();
        private final Map<String, Hook<StatementParser>> statements = new HashMap<>();
        private final Map<String, String> importedClasses = new HashMap<>();
        private final Map<String, String> importedConstants = new HashMap<>();
        private final Function<String, List<String>> hinter;
        private final Map<String, String> qualifiers = new HashMap<>();
        private final Map<String, String> preferredQualifier = new HashMap<>();
        private final Map<String, Map<String, Binding>> members = new HashMap<>();
        private final Map<String, Set<String>> moduleConstants = new HashMap<>();
        private final Map<String, List<String>> ambiguous = new HashMap<>();
        private final Map<String, CollectionFactory> collections = new HashMap<>();
        private final Map<String, ShapeFactory> shapes = new HashMap<>();

        public CollectionFactory collection(String word) {
            return collections.get(word);
        }

        public ShapeFactory shape(String word) {
            return shapes.get(word);
        }

        public Syntax(Function<String, List<String>> hinter) {
            this.hinter = hinter;
        }

        public static Syntax empty() {
            return new Syntax(word -> List.of());
        }

        public boolean has(String libraryId) {
            return libraries.contains(libraryId);
        }

        public void add(Library lib, String alias) {
            addQualifiers(lib.id(), alias);

            if (!libraries.add(lib.id())) {
                return;
            }

            for (String word : lib.keywords()) {
                if (bindingWords.contains(word)) {
                    throw new LibraryException("'" + word + "' is a keyword of '" + lib.id() + "' but is already used as a name by another library.");
                }

                keywords.add(word);
            }

            lib.collections().forEach(collections::putIfAbsent);
            lib.shapes().forEach(shapes::putIfAbsent);

            for (java.util.Map.Entry<String, FunctionRef> entry : lib.functions().entrySet()) {
                put(entry.getKey(), new Binding(lib.id(), entry.getValue(), null, null));
            }

            for (java.util.Map.Entry<String, epp.value.EppValue> entry : lib.constants().entrySet()) {
                put(entry.getKey(), new Binding(lib.id(), null, entry.getValue(), null));
            }

            for (java.util.Map.Entry<String, OperandParser> entry : lib.operands().entrySet()) {
                put(entry.getKey(), new Binding(lib.id(), null, null, entry.getValue()));
            }

            for (java.util.Map.Entry<String, VerbParser> entry : lib.verbs().entrySet()) {
                Hook<VerbParser> existing = verbs.putIfAbsent(entry.getKey(), new Hook<>(lib.id(), entry.getValue()));

                if (existing != null) {
                    throw clash(entry.getKey(), existing.library(), lib.id());
                }
            }

            for (java.util.Map.Entry<String, StatementParser> entry : lib.statements().entrySet()) {
                Hook<StatementParser> existing = statements.putIfAbsent(entry.getKey(), new Hook<>(lib.id(), entry.getValue()));

                if (existing != null) {
                    throw clash(entry.getKey(), existing.library(), lib.id());
                }
            }
        }

        public void add(epp.runtime.Guts.Module module, String alias) {
            addQualifiers(module.name(), alias);

            if (!libraries.add(module.name())) {
                return;
            }

            moduleConstants.put(module.name(), module.sharedConstants());

            for (String name : module.sharedFunctions()) {
                put(name, new Binding(module.name(), module.functions().get(name), null, null));
            }

            for (String name : module.sharedClasses()) {
                String existing = importedClasses.putIfAbsent(name, module.name());

                if (existing != null) {
                    throw sharedClash("essay about " + name, existing, module.name());
                }
            }

            for (String name : module.sharedConstants()) {
                String existing = importedConstants.putIfAbsent(name, module.name());

                if (existing != null) {
                    throw sharedClash("'" + name + "'", existing, module.name());
                }
            }
        }

        private static LibraryException sharedClash(String what, String first, String second) {
            return new LibraryException(what + " is shared by both '" + first + "' and '" + second + "', so I can't tell which you mean.");
        }

        public Set<String> importedClasses() {
            return importedClasses.keySet();
        }

        public Set<String> importedConstants() {
            return importedConstants.keySet();
        }

        private static LibraryException clash(String word, String first, String second) {
            return new LibraryException("'" + word + "' is used as a keyword by both '" + first + "' and '" + second + "', so I can't tell which you mean.");
        }

        public void addAlias(String libraryId, String alias) {
            if (alias == null) {
                return;
            }

            addQualifier(alias, libraryId);
            preferredQualifier.put(libraryId, alias);
        }

        private void addQualifiers(String id, String alias) {
            addQualifier(id, id);
            preferredQualifier.putIfAbsent(id, id);

            if (alias != null) {
                addQualifier(alias, id);
                preferredQualifier.put(id, alias);
            }
        }

        private void addQualifier(String word, String id) {
            String existing = qualifiers.putIfAbsent(word, id);

            if (existing != null && !existing.equals(id)) {
                throw new LibraryException("'" + word + "' already names the library '" + existing + "'.");
            }
        }

        private void put(String name, Binding binding) {
            for (String word : name.split(" ")) {
                if (keywords.contains(word)) {
                    throw new LibraryException("'" + word + "' is a keyword in one cited library but a name in '" + binding.library() + "', so I can't tell which you mean.");
                }

                bindingWords.add(word);
            }

            members.computeIfAbsent(binding.library(), k -> new HashMap<>()).put(name, binding);
            Binding existing = bindings.putIfAbsent(name, binding);

            if (existing != null) {
                ambiguous.computeIfAbsent(name, k -> new java.util.ArrayList<>(List.of(existing.library()))).add(binding.library());
            }
        }

        public List<String> ambiguousQualifiers(String name) {
            List<String> libraries = ambiguous.get(name);

            if (libraries == null) {
                return null;
            }

            List<String> result = new java.util.ArrayList<>();

            for (String id : libraries) {
                result.add(preferredQualifier.getOrDefault(id, id));
            }

            return result;
        }

        public boolean isQualifier(String word) {
            return qualifiers.containsKey(word);
        }

        public Binding member(String qualifier, String name) {
            String id = qualifiers.get(qualifier);
            Map<String, Binding> all;

            if (id == null) {
                all = null;
            } else {
                all = members.get(id);
            }

            if (all == null) {
                return null;
            } else {
                return all.get(name);
            }
        }

        public boolean isSharedConstant(String qualifier, String name) {
            String id = qualifiers.get(qualifier);
            Set<String> constants;

            if (id == null) {
                constants = null;
            } else {
                constants = moduleConstants.get(id);
            }

            return constants != null && constants.contains(name);
        }

        public List<String> membersOf(String qualifier) {
            String id = qualifiers.get(qualifier);
            List<String> names = new java.util.ArrayList<>();

            if (id != null && members.containsKey(id)) {
                names.addAll(members.get(id).keySet());
            }

            if (id != null && moduleConstants.containsKey(id)) {
                names.addAll(moduleConstants.get(id));
            }

            java.util.Collections.sort(names);

            return names;
        }

        public Set<String> keywords() {
            return keywords;
        }

        public Hook<VerbParser> verb(String word) {
            return verbs.get(word);
        }

        public Hook<StatementParser> statement(String word) {
            return statements.get(word);
        }

        public Binding lookup(String name) {
            return bindings.get(name);
        }

        public List<String> librariesProviding(String word) {
            return hinter.apply(word);
        }
    }
}
