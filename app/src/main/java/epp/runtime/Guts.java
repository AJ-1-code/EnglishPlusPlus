package epp.runtime;

import epp.ast.Stmt;
import epp.lib.Loading.FunctionRef;
import epp.value.EppValue.EppType;
import epp.value.EppValue;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class Guts {
    // all the runtime stuff, in one place, so i stop losing it
    public static final class Environment {
        // a box of variables inside a bigger box of variables
        private final Environment parent;
        private final HashMap<String, EppValue> variables = new HashMap<>(8);
        private HashSet<String> constants;
        private HashMap<String, EppType> types;

        public Environment(Environment parent) {
            this.parent = parent;
        }

        public boolean declaredHere(String name) {
            return variables.containsKey(name);
        }

        public void define(String name, EppValue value, boolean constant) {
            define(name, value, constant, null);
        }

        public void define(String name, EppValue value, boolean constant, EppType type) {
            variables.put(name, value);

            if (constant) {
                if (constants == null) {
                    constants = new HashSet<>(4);
                }

                constants.add(name);
            } else if (constants != null) {
                constants.remove(name);
            }

            if (type != null) {
                if (types == null) {
                    types = new HashMap<>(4);
                }

                types.put(name, type);
            } else if (types != null) {
                types.remove(name);
            }
        }

        public Environment owner(String name) {
            // System.out.println("who has " + name + "?");
            for (Environment e = this; e != null; e = e.parent) {
                if (e.variables.containsKey(name)) {
                    return e;
                }
            }

            return null;
        }

        public EppValue find(String name) {
            for (Environment e = this; e != null; e = e.parent) {
                EppValue value = e.variables.get(name);

                if (value != null) {
                    return value;
                }
            }

            return null;
        }

        public EppValue getHere(String name) {
            return variables.get(name);
        }

        public void setHere(String name, EppValue value) {
            variables.put(name, value);
        }

        public boolean isConstantHere(String name) {
            return constants != null && constants.contains(name);
        }

        public EppType typeHere(String name) {
            if (types == null) {
                return null;
            } else {
                return types.get(name);
            }
        }
    }

    public static final class EppClass {

        private final String name;
        private final Stmt.Block header;
        private final Map<String, Stmt.MethodDef> methods;
        private final Stmt.Block closing;
        private final Environment definedIn;
        private final Module module;

        public EppClass(String name, Stmt.Block header, Map<String, Stmt.MethodDef> methods, Stmt.Block closing, Environment definedIn, Module module) {
            this.name = name;
            this.header = header;
            this.methods = methods;
            this.closing = closing;
            this.definedIn = definedIn;
            this.module = module;
        }

        public String name() {
            return name;
        }

        public Stmt.Block header() {
            return header;
        }

        public Map<String, Stmt.MethodDef> methods() {
            return methods;
        }

        public Stmt.Block closing() {
            return closing;
        }

        public Environment definedIn() {
            return definedIn;
        }

        public Module module() {
            return module;
        }
    }

    public static final class EppObject {
        private final EppClass eppClass;
        private final Environment fields;
        private boolean closed = false;
        private boolean kept = false;
        private boolean returning = false;

        public EppObject(EppClass eppClass) {
            this.eppClass = eppClass;
            this.fields = new Environment(eppClass.definedIn());
        }

        public EppClass getEppClass() {
            return eppClass;
        }

        public Environment getFields() {
            return fields;
        }

        public boolean isKept() {
            return kept;
        }

        public void keep() {
            kept = true;
        }

        public boolean isReturning() {
            return returning;
        }

        public void setReturning(boolean value) {
            returning = value;
        }

        public boolean isClosed() {
            return closed;
        }

        public void markClosed() {
            closed = true;
        }
    }

    public static final class Module {
        public enum State {
            PARSED, LOADING, READY, FAILED
        }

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

        public Module(String name, Path path, boolean main, String[] sourceLines, Stmt.Block program, Map<String, FunctionRef> functions, Set<String> sharedFunctions, Set<String> sharedClasses, Set<String> sharedConstants) {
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

        public String name() {
            return name;
        }

        public Path path() {
            return path;
        }

        public boolean isMain() {
            return main;
        }

        public String displayName() {
            if (main || path == null) {
                return null;
            } else {
                return path.getFileName().toString();
            }
        }

        public String[] sourceLines() {
            return sourceLines;
        }

        public Stmt.Block program() {
            return program;
        }

        public Environment globals() {
            return globals;
        }

        public Map<String, EppClass> classes() {
            return classes;
        }

        public Set<String> sharedFunctions() {
            return sharedFunctions;
        }

        public Set<String> sharedClasses() {
            return sharedClasses;
        }

        public Set<String> sharedConstants() {
            return sharedConstants;
        }

        public Map<String, FunctionRef> functions() {
            return functions;
        }

        public State state() {
            return state;
        }

        public void setState(State state) {
            this.state = state;
        }
    }

    public static final class Signals {
        // using exceptions for "leave" and "skip" is cursed but it works. (for now, until then, dont touch!)
        private Signals() {
        }

        public static class Leave extends RuntimeException {
            public Leave() {
                super(null, null, false, false);
            }
        }

        public static class Skip extends RuntimeException {
            public Skip() {
                super(null, null, false, false);
            }
        }

        public static class GiveBack extends RuntimeException {
            public final EppValue value;

            public GiveBack(EppValue value) {
                super(null, null, false, false);
                this.value = value;
            }
        }

        public static class End extends RuntimeException {
            public End() {
                super(null, null, false, false);
            }
        }
    }
}
