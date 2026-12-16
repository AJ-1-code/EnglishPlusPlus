package epp.runtime;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import epp.ast.Stmt;
import epp.lib.FunctionRef;

/**
 * One EPP source file with its own world: its own top-level variables, essays and functions.
 * The program you run is a module, and so is every EPP library it cites.
 *
 * A module shares only what it names in "share" sentences; everything else stays private.
 */
public final class Module {

    public enum State { PARSED, LOADING, READY, FAILED }

    private final String name;
    private final Path path;
    private final boolean main;
    private final String[] sourceLines;
    private final Stmt.Block program;

    private final Environment globals = new Environment(null);
    private final Map<String, EppClass> classes = new HashMap<>();
    private final Map<String, FunctionRef> functions;

    private final Set<String> sharedFunctions;
    private final Set<String> sharedClasses;
    private final Set<String> sharedConstants;

    private State state = State.PARSED;

    public Module(String name, Path path, boolean main, String[] sourceLines, Stmt.Block program,
                  Map<String, FunctionRef> functions, Set<String> sharedFunctions,
                  Set<String> sharedClasses, Set<String> sharedConstants) {
        this.name = name;
        this.path = path;
        this.main = main;
        this.sourceLines = sourceLines;
        this.program = program;
        this.functions = functions;
        this.sharedFunctions = sharedFunctions;
        this.sharedClasses = sharedClasses;
        this.sharedConstants = sharedConstants;

        for (FunctionRef function : functions.values()) {
            function.setModule(this);
        }
    }

    /** The name used in "cite <name>." (for the main program, its file name). */
    public String name() { return name; }

    public Path path() { return path; }

    public boolean isMain() { return main; }

    /** The file name to show in errors, or null for the main program (whose errors show no file). */
    public String displayName() {
        return main || path == null ? null : path.getFileName().toString();
    }

    public String[] sourceLines() { return sourceLines; }

    public Stmt.Block program() { return program; }

    public Environment globals() { return globals; }

    public Map<String, EppClass> classes() { return classes; }

    public Set<String> sharedFunctions() { return sharedFunctions; }

    public Set<String> sharedClasses() { return sharedClasses; }

    public Set<String> sharedConstants() { return sharedConstants; }

    public Map<String, FunctionRef> functions() { return functions; }

    public State state() { return state; }

    public void setState(State state) { this.state = state; }
}
