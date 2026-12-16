package epp.lib;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import epp.ast.Stmt;
import epp.errors.EppError;
import epp.reader.Lexer;
import epp.reader.Parser;
import epp.reader.Vocabulary;
import epp.runtime.Module;
import epp.token.Token;

/**
 * Turns source files into modules. Libraries are resolved between lexing and parsing, so the parser
 * already knows every library name by the time it needs one: Java libraries register their syntax,
 * and EPP libraries are parsed first so their functions and essays are known.
 */
public final class Frontend {

    private final LibraryLoader javaLibraries;

    /** Every EPP library parsed so far, by file, so each one is read and run only once. */
    private final Map<Path, Module> parsed = new HashMap<>();

    /** The files being parsed right now (outermost first), for spotting circular cites. */
    private final List<Path> loadingPaths = new ArrayList<>();
    private final List<String> loadingNames = new ArrayList<>();

    public Frontend(LibraryLoader javaLibraries) {
        this.javaLibraries = javaLibraries;
    }

    /** The program the user ran. */
    public Module compileMain(String code, Path file) {
        return compile(code, file, baseName(file), true);
    }

    /** Parse an EPP library file on its own, to check it. Throws EppError if it is invalid. */
    public Module compileLibrary(Path file) throws IOException {
        String code = Files.readString(file, StandardCharsets.UTF_8);
        return compile(code, file, baseName(file), false);
    }

    private Module compile(String code, Path file, String name, boolean main) {
        Path canonical = file == null ? null : file.toAbsolutePath().normalize();

        if (canonical != null) {
            loadingPaths.add(canonical);
            loadingNames.add(name);
        }

        try {
            return compileBody(code, canonical, name, main);
        } catch (EppError e) {
            // The innermost file wins, so an error is labelled with the file it really happened in.
            if (!main && canonical != null) e.inFile(canonical.getFileName().toString());
            throw e;
        } finally {
            if (canonical != null) {
                loadingPaths.remove(loadingPaths.size() - 1);
                loadingNames.remove(loadingNames.size() - 1);
            }
        }
    }

    private Module compileBody(String code, Path file, String name, boolean main) {
        Path directory = file == null || file.getParent() == null ? Path.of(".").toAbsolutePath().normalize() : file.getParent();

        // Does the file start with "set dialect to ..."? Only its first sentence is read to find out, with the
        // standard rules (a dialect's own symbols would be unreadable before the dialect is known).
        Vocabulary vocabulary = Vocabulary.core();
        Lexer first = new Lexer(code, Set.of(), vocabulary);
        Token dialect = CiteScanner.findDialect(first.tokenizeFirstSentence(), first.getSourceLines());

        if (dialect != null) {
            vocabulary = vocabulary.plus(loadDialect(dialect, directory, first.getSourceLines()));
        }

        Lexer lexer = new Lexer(code, Set.of(), vocabulary);
        if (dialect != null) lexer.setPreludeLines(dialect.line);   // that sentence keeps the standard rules
        Token[] tokens = lexer.tokenize();
        String[] lines = lexer.getSourceLines();

        Syntax syntax = new Syntax(javaLibraries::providersOf);
        List<Stmt> cites = new ArrayList<>();

        for (CiteScanner.Cite cite : CiteScanner.scan(tokens, lines).cites()) {
            Token cited = cite.name();
            String alias = cite.alias() == null ? null : cite.alias().value;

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

            if (library != null && libraryFile != null) {
                throw new EppError("CiteError", cited, lines,
                    "'" + cited.value + "' is both a Java library and an EPP file (" + libraryFile + "), so I can't tell which you mean.",
                    "Rename the EPP file.");
            }

            try {
                if (library != null) {
                    syntax.add(library, alias);
                } else if (libraryFile != null) {
                    Module module = loadLibrary(libraryFile, cited, lines, main ? null : file.getFileName().toString());
                    syntax.add(module, alias);
                    cites.add(new Stmt.Cite(cited, module));
                } else {
                    throw new EppError("CiteError", cited, lines,
                        "I couldn't find a library called '" + cited.value + "'.",
                        "Java libraries: " + String.join(", ", javaLibraries.ids())
                            + ". EPP libraries are files like '" + cited.value + ".epp' next to your program or in "
                            + LibraryLoader.modulesDir() + ". Install a Java library with: english research <file>.java"
                            + describeProblems());
                }
            } catch (LibraryException e) {
                throw new EppError("CiteError", cited, lines, e.getMessage(),
                    "Cite only one of the libraries that clash.");
            }
        }

        // Libraries may reserve keywords. Lexing is a pure function of the source and the keyword table,
        // so when keywords were added we simply lex again with them.
        if (!syntax.keywords().isEmpty()) {
            lexer = new Lexer(code, syntax.keywords(), vocabulary);
            if (dialect != null) lexer.setPreludeLines(dialect.line);
            tokens = lexer.tokenize();
            lines = lexer.getSourceLines();
        }

        Parser parser = new Parser(tokens, lines, syntax, name);
        Stmt.Block body = parser.parseProgram();

        // Run the cites first: each library is loaded before anything in this file uses it.
        List<Stmt> statements = new ArrayList<>(cites);
        statements.addAll(body.statements());
        Stmt.Block program = new Stmt.Block(body.at(), statements, false);

        return new Module(name, file, main, lines, program, parser.functions(),
            parser.sharedFunctions(), parser.sharedClasses(), parser.sharedConstants());
    }

    private Vocabulary loadDialect(Token name, Path directory, String[] lines) {
        try {
            Vocabulary dialect = Dialects.find(name.value, directory);

            if (dialect == null) {
                throw new EppError("DialectError", name, lines,
                    "I don't know a dialect called '" + name.value + "'.",
                    "Available dialects: " + String.join(", ", Dialects.available(directory))
                        + ". Install your own with: english research <name>.dialect");
            }

            return dialect;
        } catch (Vocabulary.VocabularyException e) {
            throw new EppError("DialectError", name, lines, "The dialect '" + name.value + "' has a problem: " + e.getMessage(),
                "Each line of a dialect file looks like: equals = be");
        } catch (IOException e) {
            throw new EppError("DialectError", name, lines, "I couldn't read the dialect '" + name.value + "': " + e.getMessage(),
                "Check the file's permissions.");
        }
    }

    /** Parse an EPP library cited from another file, or reuse it if it was already parsed. */
    private Module loadLibrary(Path file, Token cited, String[] citingLines, String citingFile) {
        Path canonical = file.toAbsolutePath().normalize();

        int cycleStart = loadingPaths.indexOf(canonical);
        if (cycleStart >= 0) {
            List<String> chain = new ArrayList<>(loadingNames.subList(cycleStart, loadingNames.size()));
            chain.add(cited.value);
            throw new EppError("CiteError", cited, citingLines,
                "Circular cite: " + String.join(" cites ", chain) + ".",
                "Libraries can't cite each other in a circle. Move what they share into a third library.");
        }

        Module existing = parsed.get(canonical);
        if (existing != null) return existing;

        String code;
        try {
            code = Files.readString(canonical, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new EppError("CiteError", cited, citingLines,
                "I found '" + canonical + "' but couldn't read it: " + e.getMessage(),
                "Check the file's permissions.");
        }

        Module module;
        try {
            module = compile(code, canonical, cited.value, false);
        } catch (EppError e) {
            throw e.addContext("while loading library '" + cited.value + "', cited on line " + cited.line
                + (citingFile != null ? " of " + citingFile : ""));
        }

        parsed.put(canonical, module);
        return module;
    }

    /** name.epp next to the citing file, then in the shared modules folder. */
    private static Path findLibraryFile(String name, Path directory) {
        for (Path folder : List.of(directory, LibraryLoader.modulesDir())) {
            Path candidate = folder.resolve(name + ".epp");
            if (Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    private static String baseName(Path file) {
        if (file == null) return "main";
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name).toLowerCase(Locale.ROOT);
    }

    private String describeProblems() {
        if (javaLibraries.problems().isEmpty()) return "";

        StringBuilder text = new StringBuilder(" Some installed libraries could not be loaded:");
        javaLibraries.problems().forEach((origin, why) -> text.append(" [").append(origin).append(": ").append(why).append("]"));
        return text.toString();
    }
}
