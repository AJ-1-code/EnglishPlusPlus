package epp.reader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import epp.ast.Expr;
import epp.ast.Stmt;
import epp.ast.Stmt.End;
import epp.errors.EppError;
import epp.lib.Call;
import epp.lib.EppNative;
import epp.runtime.Environment;
import epp.runtime.EppClass;
import epp.runtime.EppObject;
import epp.runtime.NdArray;
import epp.runtime.Module;
import epp.runtime.Signals;
import epp.token.Token;
import epp.token.TokenType;
import epp.value.EppGrid;
import epp.value.EppValue;

/** Runs an AST produced by the Parser. */
public class Interpreter {

    private static final int MAX_CALL_DEPTH = 3000;

    private final Module main;

    // The module whose code is running right now. These follow it as a library's code is entered and left.
    private Module current;
    private String[] sourceLines;
    private Map<String, EppClass> classes;

    private Environment env;
    private EppObject self = null;
    private int callDepth = 0;

    private final List<EppObject> liveObjects = new ArrayList<>();
    private BufferedReader stdin;

    public Interpreter(Module main) {
        this.main = main;
        switchTo(main);
        this.env = main.globals();
    }

    /** Make this module the one whose code is running. Returns the one that was, to switch back to. */
    private Module switchTo(Module module) {
        Module previous = current;
        current = module;
        sourceLines = module.sourceLines();
        classes = module.classes();
        return previous;
    }

    public void run() {
        EppError failure = null;
        main.setState(Module.State.READY);

        try {
            for (Stmt statement : main.program().statements()) {
                exec(statement);
            }
        } catch (EppError error) {
            failure = error;
        }

        // Essays that were never closed get their closing hooks, newest first.
        for (int i = liveObjects.size() - 1; i >= 0; i--) {
            try {
                closeObject(liveObjects.get(i));
            } catch (EppError error) {
                if (failure == null) failure = error;
            }
        }

        System.out.flush();

        if (failure != null) throw failure;
    }

    private EppError error(String type, Token at, String message, String suggestion) {
        return new EppError(type, at, sourceLines, message, suggestion).inFile(current.displayName());
    }

    // EPP libraries

    private void execCite(Stmt.Cite cite) {
        Module module = cite.module();
        loadModule(module, cite.at());

        // Bring in what the library shares. Functions were already resolved while parsing.
        for (String name : module.sharedConstants()) {
            EppValue value = module.globals().getHere(name);
            if (value != null) env.define(name, value.copyForAssignment(), true);
        }

        for (String name : module.sharedClasses()) {
            EppClass shared = module.classes().get(name);
            if (shared == null) continue;

            EppClass existing = classes.get(name);
            if (existing != null && existing != shared) {
                throw error("CiteError", cite.at(),
                    "There is already an essay about '" + name + "', so '" + module.name() + "' can't share its own.",
                    "Rename one of the essays.");
            }

            classes.put(name, shared);
        }
    }

    /** Runs a library's top-level code, once. Its own cites run first, so dependencies load first. */
    private void loadModule(Module module, Token at) {
        switch (module.state()) {
            case READY -> { return; }
            case LOADING -> throw error("CiteError", at,
                "The library '" + module.name() + "' is still loading.",
                "Libraries can't cite each other in a circle.");
            case FAILED -> throw error("CiteError", at,
                "The library '" + module.name() + "' failed to load earlier.",
                "Fix the error in that library first.");
            default -> { }
        }

        module.setState(Module.State.LOADING);

        String citedFrom = current.displayName();
        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(module);
        env = module.globals();
        self = null;

        try {
            for (Stmt statement : module.program().statements()) {
                exec(statement);
            }
            module.setState(Module.State.READY);
        } catch (EppError e) {
            module.setState(Module.State.FAILED);
            throw e.addContext("while loading library '" + module.name() + "', cited on line " + at.line
                + (citedFrom != null ? " of " + citedFrom : ""));
        } finally {
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }

    /** Calls a function written in EPP, in the world of the library that defines it. */
    private EppValue callFunction(Expr.Call call, List<EppValue> args) {
        epp.lib.FunctionRef function = call.function();
        Stmt.MethodDef definition = function.definition();
        Module module = function.module();

        if (module.state() != Module.State.READY && module.state() != Module.State.LOADING) {
            throw error("CiteError", call.at(),
                "The library that defines '" + function.name() + "' has not been loaded.",
                "Add 'cite " + module.name() + ".' at the top of your file.");
        }

        if (callDepth >= MAX_CALL_DEPTH) {
            throw error("RecursionError", call.at(),
                "'" + function.name() + "' called itself too many times.",
                "Make sure the function eventually stops calling itself.");
        }

        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(module);

        env = new Environment(module.globals());
        self = null;
        callDepth++;

        try {
            for (int i = 0; i < args.size(); i++) {
                env.define(definition.params().get(i), args.get(i).copyForAssignment(), false);
            }

            exec(definition.body());
            return EppValue.NOTHING;
        } catch (Signals.GiveBack result) {
            return result.value;
        } finally {
            callDepth--;
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }


    private void exec(Stmt statement) {
        switch (statement) {
            case Stmt.Block b -> execBlock(b);
            case Stmt.Print p -> System.out.println(eval(p.value()));
            case Stmt.Write c -> System.out.print(eval(c.value()));
            case Stmt.Wipe wipe -> {
                try {
                    new ProcessBuilder("cmd", "/c", "cls")
                        .inheritIO()
                        .start()
                        .waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            }
            case Stmt.Debug d -> execDebug(d);
            case Stmt.Declare d -> declare(d, null);
            case Stmt.Assign a -> execAssign(a);
            case Stmt.FieldAssign f -> execFieldAssign(f);
            case Stmt.ListOp l -> execListOp(l);
            case Stmt.ExprStmt e -> eval(e.expr());
            case Stmt.If i -> execIf(i);
            case Stmt.Check c -> execCheck(c);
            case Stmt.Cite c -> execCite(c);
            case Stmt.IndexSet s -> execIndexSet(s);
            case Stmt.FunctionDef f -> { }
            case Stmt.Share s -> { }
            case Stmt.Ext x -> execExt(x);
            case Stmt.While w -> execWhile(w);
            case Stmt.ForEach f -> execForEach(f);
            case Stmt.ForRange f -> execForRange(f);
            case Stmt.Leave l -> throw new Signals.Leave();
            case Stmt.Skip s -> throw new Signals.Skip();
            case Stmt.GiveBack g -> throw new Signals.GiveBack(
                g.value() == null ? EppValue.NOTHING : eval(g.value()).copyForAssignment());
            case Stmt.Try t -> execTry(t);
            case Stmt.ClassDef c -> execClassDef(c);
            case Stmt.Close c -> execClose(c);
            case Stmt.Wait wait -> execWait(wait);
            case Stmt.End end -> throw new Signals.End();
        }
    }

    private void execBlock(Stmt.Block block) {
        if (!block.scoped()) {
            for (Stmt s : block.statements()) exec(s);
            return;
        }

        Environment saved = env;
        env = new Environment(saved);

        try {
            for (Stmt s : block.statements()) exec(s);
        } finally {
            env = saved;
        }
    }

    private void execWait(Stmt.Wait stmt) {
        EppValue duration = eval(stmt.value());

        if (!duration.isNumber()) {
            throw error("TypeError", stmt.at(),
                "Wait requires a number.",
                "Provide a duration in milliseconds.");
        }

        long milliseconds = (long) duration.asNumber();

        if (milliseconds < 0) {
            throw error("ValueError", stmt.at(),
                "Wait duration cannot be negative.",
                "Provide zero or a positive number of milliseconds.");
        }

        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void execDebug(Stmt.Debug d) {
        EppValue value = eval(d.value());
        String label = d.value() instanceof Expr.Variable v ? v.name() + " " : "";
        System.out.println("[debug] " + label + "(" + value.typeName() + "): " + value);
    }

    private void declare(Stmt.Declare d, EppValue override) {
        Token at = d.at();

        if (env.declaredHere(d.name())) {
            if (env.isConstantHere(d.name())) {
                throw error("ImmutabilityError", at,
                    "You declared 'the " + d.name() + "' as definitive, so its contents cannot be changed.",
                    "Declare it with 'a' or 'an' if you plan to change it later.");
            }

            throw error("GrammarError", at,
                "'" + d.name() + "' has already been introduced in this block!",
                "To update it, write '" + d.name() + " equals ...' without an article.");
        }

        EppValue value = override != null ? override : eval(d.init());
        env.define(d.name(), value.copyForAssignment(), d.constant());
    }

    private void execAssign(Stmt.Assign a) {
        Environment owner = env.owner(a.name());

        if (owner == null) {
            throw error("ReferenceError", a.at(),
                "You haven't introduced '" + a.name() + "' yet.",
                "Introduce it first using 'a " + a.name() + " equals ...'.");
        }

        if (owner.isConstantHere(a.name())) {
            throw error("ImmutabilityError", a.at(),
                "You declared 'the " + a.name() + "' as definitive, so it cannot be changed.",
                "Declare it with 'a' or 'an' if you plan to change it later.");
        }

        owner.setHere(a.name(), eval(a.value()).copyForAssignment());
    }

    private void execFieldAssign(Stmt.FieldAssign f) {
        EppValue holder = eval(f.object());

        if (holder.isNative()) {
            assignNativeProperty(f, holder.asNative());
            return;
        }

        EppObject object = requireObject(holder, f.object(), "change a field of");
        Environment fields = object.getFields();

        if (!fields.declaredHere(f.field())) {
            throw error("ReferenceError", f.at(),
                "This essay has no field called '" + f.field() + "'.",
                "Fields are declared in the 'header do' section.");
        }

        if (fields.isConstantHere(f.field())) {
            throw error("ImmutabilityError", f.at(),
                "The field '" + f.field() + "' was declared with 'the', so it cannot be changed.",
                "Declare it with 'a' or 'an' in the header if it needs to change.");
        }

        fields.setHere(f.field(), eval(f.value()).copyForAssignment());
    }

    private void checkMutable(Expr target, Token at) {
        if (target instanceof Expr.Variable v) {
            Environment owner = env.owner(v.name());

            if (owner != null && owner.isConstantHere(v.name())) {
                throw error("ImmutabilityError", at,
                    "You declared 'the " + v.name() + "' as definitive, so its contents cannot be changed.",
                    "Declare it with 'a' or 'an' if you plan to modify it.");
            }
        } else if (target instanceof Expr.Field f) {
            EppValue holder = eval(f.object());

            // Custom values manage their own properties.
            if (holder.isNative()) return;

            EppObject object = requireObject(holder, f.object(), "change a field of");

            if (object.getFields().isConstantHere(f.name())) {
                throw error("ImmutabilityError", at,
                    "The field '" + f.name() + "' was declared with 'the', so its contents cannot be changed.",
                    "Declare it with 'a' or 'an' in the header.");
            }
        }
    }

    private void execListOp(Stmt.ListOp op) {
        checkMutable(op.target(), op.at());
        EppValue container = eval(op.target());

        switch (op.kind()) {
            case ADD -> {
                List<EppValue> list = requireListValue(container, op.at());
                list.add(eval(op.a()).copyForAssignment());
            }

            case REMOVE_VALUE -> {
                List<EppValue> list = requireListValue(container, op.at());
                EppValue value = eval(op.a());

                if (!list.remove(value)) {
                    throw error("ValueError", op.at(),
                        "The list does not contain '" + value + "'.",
                        "Only remove values that are present, or use 'remove item <index>'.");
                }
            }

            case REMOVE_AT -> {
                List<EppValue> list = requireListValue(container, op.at());
                int index = checkedIndex(eval(op.a()), list.size(), op.at(), false);
                list.remove(index);
            }

            case INSERT -> {
                List<EppValue> list = requireListValue(container, op.at());
                EppValue value = eval(op.a()).copyForAssignment();
                int index = checkedIndex(eval(op.b()), list.size(), op.at(), true);
                list.add(index, value);
            }

            case CLEAR -> {
                if (container.isGrid()) {
                    EppGrid grid = container.asGrid();
                    for (int i = 0; i < grid.size(); i++) grid.setFlat(i, EppValue.number(0));
                } else {
                    requireListValue(container, op.at()).clear();
                }
            }

            case SET -> {
                List<EppValue> list = requireListValue(container, op.at());
                int index = checkedIndex(eval(op.a()), list.size(), op.at(), false);
                list.set(index, eval(op.b()).copyForAssignment());
            }

            case SET_CELL -> {
                if (!container.isGrid()) {
                    throw error("TypeError", op.at(),
                        "'set <row> by <column> to ...' needs a grid.",
                        "For lists, write: my list set 0 to 5.");
                }

                EppGrid grid = container.asGrid();
                int row = checkedIndex(eval(op.a()), grid.rows, op.at(), false);
                int col = checkedIndex(eval(op.b()), grid.cols, op.at(), false);
                grid.set(row, col, eval(op.c()).copyForAssignment());
            }
        }
    }

    private List<EppValue> requireListValue(EppValue value, Token at) {
        if (!value.isList()) {
            throw error("TypeError", at,
                "This operation requires a list, but found a " + value.typeName() + ".",
                "Use a list, or 'set <row> by <column> to ...' for grids.");
        }
        return value.asList();
    }

    private void execIf(Stmt.If statement) {
        for (Stmt.Branch branch : statement.branches()) {
            if (evalCondition(branch.condition())) {
                exec(branch.body());
                return;
            }
        }

        if (statement.otherwise() != null) {
            exec(statement.otherwise());
        }
    }

    private void execCheck(Stmt.Check statement) {
        EppValue subject = eval(statement.subject());

        for (Stmt.Case branch : statement.cases()) {
            for (Expr candidate : branch.values()) {
                if (subject.equals(eval(candidate))) {
                    exec(branch.body());
                    return;
                }
            }
        }

        if (statement.otherwise() != null) {
            exec(statement.otherwise());
        }
    }

    private void execWhile(Stmt.While loop) {
        while (evalCondition(loop.condition())) {
            try {
                exec(loop.body());
            } catch (Signals.Skip skip) {
                // continue
            } catch (Signals.Leave leave) {
                break;
            }
        }
    }

    private void execForEach(Stmt.ForEach loop) {
        EppValue iterable = eval(loop.iterable());
        List<EppValue> items = new ArrayList<>();

        if (iterable.isList()) {
            items.addAll(iterable.asList());
        } else if (iterable.isGrid()) {
            EppGrid grid = iterable.asGrid();
            for (int i = 0; i < grid.size(); i++) items.add(grid.getFlat(i));
        } else if (iterable.isString()) {
            for (char c : iterable.asString().toCharArray()) items.add(EppValue.string(String.valueOf(c)));
        } else {
            List<EppValue> custom = null;

            if (iterable.isNative()) {
                EppNative native_ = iterable.asNative();
                Call call = new Call("items", loop.at(), sourceLines, List.of());
                custom = nativeAction(loop.at(), () -> native_.items(call));
            }

            if (custom == null) {
                throw error("TypeError", loop.at(),
                    "You can only loop over a list, a grid, or text, not a " + iterable.typeName() + ".",
                    "Write: for each in my list do ...");
            }

            items.addAll(custom);
        }

        for (EppValue item : items) {
            if (runLoopBody(loop.body(), loop.variable(), item.copyForAssignment())) break;
        }
    }

    private void execForRange(Stmt.ForRange loop) {
        double from = requireNumber(eval(loop.from()), loop.at(), "The start of a counting loop");
        double to = requireNumber(eval(loop.to()), loop.at(), "The end of a counting loop");
        double step = loop.step() == null
            ? 1 : requireNumber(eval(loop.step()), loop.at(), "The step of a counting loop");

        if (step == 0) {
            throw error("ValueError", loop.at(),
                "A counting loop with a step of 0 would never end.",
                "Use a non-zero step, like 'by 1' or 'by -1'.");
        }

        for (double i = from; step > 0 ? i <= to : i >= to; i += step) {
            if (runLoopBody(loop.body(), loop.variable(), EppValue.number(i))) break;
        }
    }

    /** Runs one iteration in its own scope. Returns true when the loop should stop. */
    private boolean runLoopBody(Stmt body, String variable, EppValue value) {
        Environment saved = env;
        env = new Environment(saved);
        env.define(variable, value, true);

        try {
            exec(body);
        } catch (Signals.Skip skip) {
            // continue
        } catch (Signals.Leave leave) {
            return true;
        } finally {
            env = saved;
        }

        return false;
    }

    private void execTry(Stmt.Try t) {
        EppError failure = null;

        try {
            exec(t.body());
        } catch (EppError error) {
            failure = error;
        }

        if (failure != null) {
            if (t.catchBody() == null) throw failure;

            Environment saved = env;
            env = new Environment(saved);

            try {
                if (t.catchVariable() != null) {
                    env.define(t.catchVariable(), EppValue.string(failure.getMessage()), true);
                }
                exec(t.catchBody());
            } finally {
                env = saved;
            }
        } else if (t.elseBody() != null) {
            exec(t.elseBody());
        }
    }

    private void execClassDef(Stmt.ClassDef c) {
        if (classes.containsKey(c.name())) {
            throw error("GrammarError", c.at(),
                "There is already an essay about '" + c.name() + "'.",
                "Pick a different name.");
        }

        Map<String, Stmt.MethodDef> methods = new HashMap<>();
        for (Stmt.MethodDef m : c.methods()) {
            if (methods.put(m.name(), m) != null) {
                throw error("GrammarError", m.at(),
                    "The method '" + m.name() + "' is defined twice.",
                    "Give each method a different name.");
            }
        }

        classes.put(c.name(), new EppClass(c.name(), c.header(), methods, c.closing(), env, current));
    }

    private EppValue instantiate(Expr.NewObject n) {
        EppClass eppClass = classes.get(n.className());

        if (eppClass == null) {
            throw error("ReferenceError", n.at(),
                "The essay about '" + n.className() + "' has not been defined yet.",
                "Define it before creating one.");
        }

        List<EppValue> args = new ArrayList<>();
        for (Expr arg : n.args()) args.add(eval(arg));

        int fieldCount = 0;
        for (Stmt s : eppClass.header().statements()) {
            if (s instanceof Stmt.Declare) fieldCount++;
        }

        if (args.size() > fieldCount) {
            throw error("ArityError", n.at(),
                "An essay about " + n.className() + " has " + fieldCount
                    + " field(s) to fill in, but you gave " + args.size() + " value(s).",
                "Pass at most one value per field, in the order the header declares them.");
        }

        EppObject object = new EppObject(eppClass);

        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(eppClass.module());
        env = object.getFields();
        self = object;

        try {
            int index = 0;

            for (Stmt s : eppClass.header().statements()) {
                if (s instanceof Stmt.Declare d) {
                    EppValue override = index < args.size() ? args.get(index) : null;
                    index++;
                    declare(d, override);
                } else {
                    exec(s);
                }
            }
        } finally {
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }

        liveObjects.add(object);
        return EppValue.object(object);
    }

    private EppValue callMethod(Token at, EppObject object, String name, List<EppValue> args) {
        Stmt.MethodDef method = object.getEppClass().methods().get(name);

        if (method == null) {
            throw error("ReferenceError", at,
                "An essay about " + object.getEppClass().name() + " doesn't know how to '" + name + "'.",
                "Define it in the body with: to " + name + " use ... do ... stop.");
        }

        if (method.params().size() != args.size()) {
            throw error("ArityError", at,
                "'" + name + "' needs " + method.params().size() + " value(s), but you gave " + args.size() + ".",
                method.params().isEmpty()
                    ? "Call it with 'using nothing' or without 'using'."
                    : "Call it with: " + name + " using " + String.join(", ", method.params()) + ".");
        }

        if (callDepth >= MAX_CALL_DEPTH) {
            throw error("RecursionError", at,
                "'" + name + "' called itself too many times.",
                "Make sure the method eventually stops calling itself.");
        }

        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(object.getEppClass().module());

        env = new Environment(object.getFields());
        self = object;
        callDepth++;

        try {
            for (int i = 0; i < args.size(); i++) {
                env.define(method.params().get(i), args.get(i).copyForAssignment(), false);
            }

            exec(method.body());
            return EppValue.NOTHING;
        } catch (Signals.GiveBack result) {
            return result.value;
        } finally {
            callDepth--;
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }

    private void closeObject(EppObject object) {
        if (object.isClosed()) return;
        object.markClosed();

        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(object.getEppClass().module());

        env = new Environment(object.getFields());
        self = object;

        try {
            exec(object.getEppClass().closing());
        } finally {
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }

    private EppObject evalObject(Expr expression, String action) {
        return requireObject(eval(expression), expression, action);
    }

    private EppObject requireObject(EppValue value, Expr expression, String action) {
        if (!value.isObject()) {
            throw error("TypeError", expression.at(),
                "You can only " + action + " an essay, but this is a " + value.typeName() + ".",
                "Create one with: a my thing equals essay about <name> using nothing.");
        }

        return value.asObject();
    }

    private EppValue eval(Expr expression) {
        return switch (expression) {
            case Expr.Literal l -> l.value();
            case Expr.Variable v -> lookup(v.at(), v.name());
            case Expr.SelfRef s -> {
                if (self == null) {
                    throw error("ReferenceError", s.at(),
                        "'it' only means something inside an essay's method.",
                        "Use 'it' inside 'to ... do ... stop.'.");
                }
                yield EppValue.object(self);
            }
            case Expr.Binary b -> arithmetic(b.at(), eval(b.left()), eval(b.right()));
            case Expr.ListLiteral l -> {
                List<EppValue> items = new ArrayList<>();
                for (Expr item : l.items()) items.add(eval(item).copyForAssignment());
                yield EppValue.list(items);
            }
            case Expr.GridLiteral g -> evalGrid(g);
            case Expr.ItemOf i -> element(i.at(), eval(i.target()), eval(i.index()), null);
            case Expr.Get g -> element(g.at(), eval(g.target()), eval(g.index()),
                g.col() == null ? null : eval(g.col()));
            case Expr.LengthOf l -> evalLength(l);
            case Expr.Contains c -> evalContains(c);
            case Expr.Field f -> evalField(f);
            case Expr.MethodCall m -> {
                EppValue holder = eval(m.object());
                EppObject object = holder.isNative() ? null : requireObject(holder, m.object(), "call a method on");
                List<EppValue> args = new ArrayList<>();
                for (Expr arg : m.args()) args.add(eval(arg));
                yield object == null
                    ? callNativeMethod(m, holder.asNative(), args)
                    : callMethod(m.at(), object, m.method(), args);
            }
            case Expr.NewObject n -> instantiate(n);
            case Expr.ReadInput r -> readInput(r);
            case Expr.TypeOf t -> EppValue.string(eval(t.target()).typeName());
            case Expr.Compare c -> evalCompare(c);
            case Expr.Logic l -> {
                boolean left = evalCondition(l.left());
                if (l.isAnd()) {
                    yield EppValue.bool(left && evalCondition(l.right()));
                }
                yield EppValue.bool(left || evalCondition(l.right()));
            }
            case Expr.Not n -> EppValue.bool(!evalCondition(n.inner()));
            case Expr.Conditional c -> evalCondition(c.condition())
                ? eval(c.whenTrue()) : eval(c.whenFalse());
            case Expr.Call c -> evalCall(c);
            case Expr.ArrayLiteral a -> evalArray(a);
            case Expr.GetAt g -> evalGetAt(g);
            case Expr.Ext e -> evalExt(e);
        };
    }

    private EppValue lookup(Token at, String name) {
        Environment owner = env.owner(name);

        if (owner == null) {
            throw error("ReferenceError", at,
                "Unknown variable '" + name + "'.",
                "Introduce '" + name + "' before using it.");
        }

        return owner.getHere(name);
    }

    private boolean evalCondition(Expr expression) {
        EppValue value = eval(expression);

        if (!value.isBoolean()) {
            throw error("TypeError", expression.at(),
                "Expected a true-or-false condition, but found a " + value.typeName() + ".",
                "Use true, false, a boolean variable, or a comparison.");
        }

        return value.asBoolean();
    }

    private EppValue evalCall(Expr.Call c) {
        List<EppValue> args = new ArrayList<>();
        for (Expr argument : c.args()) args.add(eval(argument));

        if (c.function().isEpp()) return callFunction(c, args);

        String name = c.function().name();
        Call call = new Call(name, c.at(), sourceLines, args);

        EppValue result;
        try {
            result = c.function().invoke(call);
        } catch (EppError e) {
            throw e.inFile(current.displayName());
        } catch (RuntimeException e) {
            // Library code is Java; its failures must still be errors a 'try' can catch.
            throw error("LibraryError", c.at(),
                "The library function '" + name + "' failed: " + e,
                "This is a problem inside the library, not in your program.");
        }

        if (result == null) {
            throw error("LibraryError", c.at(),
                "The library function '" + name + "' did not return a value.",
                "This is a problem inside the library, not in your program.");
        }

        return result;
    }

    // custom syntax from libraries

    /** What a library's custom sentence can do while it runs. */
    private final class ExtContext implements epp.lib.Context {
        private final Token at;
        private final String name;

        ExtContext(Token at, String name) {
            this.at = at;
            this.name = name;
        }

        @Override public Token at() { return at; }

        @Override public EppValue eval(Expr expression) { return Interpreter.this.eval(expression); }

        @Override
        public <T> T nativeOf(Expr expression, Class<T> type) {
            EppValue value = Interpreter.this.eval(expression);

            if (value.isNative() && type.isInstance(value.asNative().handle())) {
                return type.cast(value.asNative().handle());
            }

            throw Interpreter.this.error("TypeError", at,
                "'" + name + "' doesn't work with a " + value.typeName() + ".",
                "Check which kind of value '" + name + "' is meant for.");
        }

        @Override
        public EppError error(String type, String message, String suggestion) {
            return Interpreter.this.error(type, at, message, suggestion);
        }
    }

    /** "A player", "An array": the capitalized article and the noun, for the start of a message. */
    private static String withArticle(String noun) {
        boolean vowel = !noun.isEmpty() && "aeiou".indexOf(Character.toLowerCase(noun.charAt(0))) >= 0;
        return (vowel ? "An " : "A ") + noun;
    }

    private EppValue evalExt(Expr.Ext e) {
        EppValue result = nativeAction(e.at(), () -> e.node().eval(new ExtContext(e.at(), e.name())));

        if (result == null) {
            throw error("LibraryError", e.at(),
                "The library syntax '" + e.name() + "' did not produce a value.",
                "This is a problem inside the library, not in your program.");
        }

        return result;
    }

    private void execExt(Stmt.Ext s) {
        nativeAction(s.at(), () -> {
            s.node().run(new ExtContext(s.at(), s.name()));
            return null;
        });
    }

    // custom (library-defined) values

    /** Runs library code, turning stray Java exceptions into errors a 'try' can catch. */
    private <R> R nativeAction(Token at, java.util.function.Supplier<R> action) {
        try {
            return action.get();
        } catch (EppError e) {
            throw e.inFile(current.displayName());
        } catch (RuntimeException e) {
            throw error("LibraryError", at,
                "A library failed: " + e,
                "This is a problem inside the library, not in your program.");
        }
    }

    private void assignNativeProperty(Stmt.FieldAssign f, EppNative custom) {
        EppValue value = eval(f.value()).copyForAssignment();
        Call call = new Call(f.field(), f.at(), sourceLines, List.of(value));

        boolean found = nativeAction(f.at(), () -> custom.setProperty(f.field(), value, call));

        if (!found) {
            throw error("ReferenceError", f.at(),
                withArticle(custom.typeName()) + " has no property called '" + f.field() + "'.",
                "Check the spelling of the property name.");
        }
    }

    private EppValue callNativeMethod(Expr.MethodCall m, EppNative custom, List<EppValue> args) {
        Call call = new Call(m.method(), m.at(), sourceLines, args);
        EppValue result = nativeAction(m.at(), () -> custom.callMethod(m.method(), call));

        if (result == null) {
            throw error("ReferenceError", m.at(),
                withArticle(custom.typeName()) + " has no method called '" + m.method() + "'.",
                "Check the spelling of the method name.");
        }

        return result;
    }

    private void execClose(Stmt.Close c) {
        EppValue target = eval(c.target());

        if (target.isNative()) {
            EppNative custom = target.asNative();
            nativeAction(c.at(), () -> {
                custom.close();
                return null;
            });
            return;
        }

        closeObject(requireObject(target, c.target(), "close"));
    }

    private EppValue evalField(Expr.Field f) {
        EppValue holder = eval(f.object());

        if (holder.isNative()) {
            EppNative custom = holder.asNative();
            Call call = new Call(f.name(), f.at(), sourceLines, List.of());
            EppValue value = nativeAction(f.at(), () -> custom.getProperty(f.name(), call));

            if (value == null) {
                throw error("ReferenceError", f.at(),
                    withArticle(custom.typeName()) + " has no property called '" + f.name() + "'.",
                    "Check the spelling of the property name.");
            }

            return value;
        }

        EppObject object = requireObject(holder, f.object(), "read a field of");
        Environment fields = object.getFields();

        if (!fields.declaredHere(f.name())) {
            throw error("ReferenceError", f.at(),
                "This essay has no field called '" + f.name() + "'.",
                "Fields are declared in the 'header do' section.");
        }

        return fields.getHere(f.name());
    }

    private EppValue evalGrid(Expr.GridLiteral g) {
        int rows = dimension(eval(g.rows()), g.at());
        int cols = dimension(eval(g.cols()), g.at());

        if (g.items() == null) {
            EppValue fill = g.fill() == null ? EppValue.number(0) : eval(g.fill());
            return EppValue.grid(new EppGrid(rows, cols, fill));
        }

        if (g.items().size() != rows * cols) {
            throw error("ValueError", g.at(),
                "A " + rows + " by " + cols + " grid needs " + (rows * cols)
                    + " values, but you gave " + g.items().size() + ".",
                "List the values row by row, or use '" + rows + " by " + cols + " grid of 0s.'");
        }

        EppGrid grid = new EppGrid(rows, cols, EppValue.number(0));
        for (int i = 0; i < g.items().size(); i++) {
            grid.setFlat(i, eval(g.items().get(i)).copyForAssignment());
        }

        return EppValue.grid(grid);
    }

    // arrays with any number of dimensions

    private EppValue evalArray(Expr.ArrayLiteral a) {
        int[] shape = new int[a.dims().size()];
        long total = 1;

        for (int d = 0; d < shape.length; d++) {
            double n = requireNumber(eval(a.dims().get(d)), a.at(), "An array size");

            if (n < 1 || n != Math.floor(n) || n > NdArray.MAX_CELLS) {
                throw error("ValueError", a.at(),
                    "An array size must be a whole number of at least 1.",
                    "Write something like: 2 by 3 by 3 array.");
            }

            shape[d] = (int) n;
            total *= shape[d];

            if (total > NdArray.MAX_CELLS) {
                throw error("ValueError", a.at(),
                    "That array would have more than " + NdArray.MAX_CELLS + " cells, which is too many.",
                    "Use smaller sizes.");
            }
        }

        if (a.items() == null) {
            EppValue fill = a.fill() == null ? EppValue.number(0) : eval(a.fill());
            return EppValue.nativeValue(new NdArray(shape, fill));
        }

        if (a.items().size() != total) {
            throw error("ValueError", a.at(),
                "An array of that shape needs " + total + " values, but you gave " + a.items().size() + ".",
                "List the values in order, or use 'of 0s' to fill every cell.");
        }

        NdArray array = new NdArray(shape, EppValue.number(0));
        for (int k = 0; k < a.items().size(); k++) {
            array.setFlat(k, eval(a.items().get(k)).copyForAssignment());
        }

        return EppValue.nativeValue(array);
    }

    private EppValue evalGetAt(Expr.GetAt g) {
        EppValue container = eval(g.container());
        List<EppValue> indices = new ArrayList<>();
        for (Expr index : g.indices()) indices.add(eval(index));

        // Custom values (like arrays) take all the positions at once.
        if (container.isNative()) {
            EppNative custom = container.asNative();
            Call call = new Call("get at", g.at(), sourceLines, indices);
            EppValue found = nativeAction(g.at(), () -> custom.item(call));

            if (found == null) {
                throw error("TypeError", g.at(),
                    withArticle(container.typeName()) + " can't be read with 'get at'.",
                    "Check what operations it supports.");
            }

            return found;
        }

        // Lists (and lists of lists) take one position per level; a grid takes a row and a column.
        EppValue current = container;
        int k = 0;

        while (k < indices.size()) {
            if (current.isGrid() && k + 1 < indices.size()) {
                current = element(g.at(), current, indices.get(k), indices.get(k + 1));
                k += 2;
            } else {
                current = element(g.at(), current, indices.get(k), null);
                k++;
            }
        }

        return current;
    }

    private void execIndexSet(Stmt.IndexSet s) {
        checkMutable(s.target(), s.at());

        EppValue current = eval(s.target());
        List<EppValue> indices = new ArrayList<>();
        for (Expr index : s.indices()) indices.add(eval(index));
        EppValue value = eval(s.value()).copyForAssignment();

        int k = 0;

        while (true) {
            int remaining = indices.size() - k;

            if (current.isNative()) {
                EppNative custom = current.asNative();
                Call call = new Call("set at", s.at(), sourceLines, new ArrayList<>(indices.subList(k, indices.size())));

                if (!nativeAction(s.at(), () -> custom.setItem(value, call))) {
                    throw error("TypeError", s.at(),
                        withArticle(current.typeName()) + " can't be changed with 'set at'.",
                        "Check what operations it supports.");
                }
                return;
            }

            if (current.isGrid() && remaining == 2) {
                EppGrid grid = current.asGrid();
                grid.set(checkedIndex(indices.get(k), grid.rows, s.at(), false),
                    checkedIndex(indices.get(k + 1), grid.cols, s.at(), false), value);
                return;
            }

            if (current.isGrid() && remaining > 2) {
                current = element(s.at(), current, indices.get(k), indices.get(k + 1));
                k += 2;
                continue;
            }

            if (current.isList()) {
                List<EppValue> list = current.asList();

                if (remaining == 1) {
                    list.set(checkedIndex(indices.get(k), list.size(), s.at(), false), value);
                    return;
                }

                current = element(s.at(), current, indices.get(k), null);
                k++;
                continue;
            }

            throw error("TypeError", s.at(),
                "'set at' needs a list, a grid, or an array, not a " + current.typeName() + ".",
                "Write: my array set at using 1, 0 to 5.");
        }
    }

    private int dimension(EppValue value, Token at) {
        double n = requireNumber(value, at, "A grid size");

        if (n < 1 || n != Math.floor(n) || n > 10_000) {
            throw error("ValueError", at,
                "A grid size must be a whole number of at least 1.",
                "Write something like: 2 by 3 grid.");
        }

        return (int) n;
    }

    private EppValue element(Token at, EppValue container, EppValue index, EppValue col) {
        if (container.isList()) {
            List<EppValue> list = container.asList();
            return list.get(checkedIndex(index, list.size(), at, false));
        }

        if (container.isString()) {
            String text = container.asString();
            int i = checkedIndex(index, text.length(), at, false);
            return EppValue.string(String.valueOf(text.charAt(i)));
        }

        if (container.isGrid()) {
            EppGrid grid = container.asGrid();

            if (col == null) {
                throw error("SyntaxError", at,
                    "A grid needs a row and a column.",
                    "Write: my grid get 0 by 1.");
            }

            return grid.get(
                checkedIndex(index, grid.rows, at, false),
                checkedIndex(col, grid.cols, at, false));
        }

        if (container.isNative()) {
            EppNative custom = container.asNative();
            Call call = new Call("item", at, sourceLines, col == null ? List.of(index) : List.of(index, col));
            EppValue found = nativeAction(at, () -> custom.item(call));
            if (found != null) return found;
        }

        throw error("TypeError", at,
            "You can only pick items out of a list, a grid, or text, not a " + container.typeName() + ".",
            "Use a list, like: item 0 of my list.");
    }

    private EppValue evalLength(Expr.LengthOf l) {
        EppValue value = eval(l.target());

        if (value.isList()) return EppValue.number(value.asList().size());
        if (value.isString()) return EppValue.number(value.asString().length());
        if (value.isGrid()) return EppValue.number(value.asGrid().size());

        if (value.isNative()) {
            EppNative custom = value.asNative();
            Call call = new Call("length", l.at(), sourceLines, List.of());
            EppValue size = nativeAction(l.at(), () -> custom.length(call));
            if (size != null) return size;
        }

        throw error("TypeError", l.at(),
            withArticle(value.typeName()) + " has no length.",
            "Ask for the length of a list, a grid, or text.");
    }

    private EppValue evalContains(Expr.Contains c) {
        EppValue container = eval(c.container());
        EppValue item = eval(c.item());

        if (container.isList()) {
            return EppValue.bool(container.asList().contains(item));
        }

        if (container.isGrid()) {
            EppGrid grid = container.asGrid();
            for (int i = 0; i < grid.size(); i++) {
                if (grid.getFlat(i).equals(item)) return EppValue.bool(true);
            }
            return EppValue.bool(false);
        }

        if (container.isString()) {
            if (!item.isString()) {
                throw error("TypeError", c.at(),
                    "Text can only contain other text.",
                    "Write: if my text contains \"abc\" then ...");
            }
            return EppValue.bool(container.asString().contains(item.asString()));
        }

        if (container.isNative()) {
            EppNative custom = container.asNative();
            Call call = new Call("contains", c.at(), sourceLines, List.of(item));
            Boolean found = nativeAction(c.at(), () -> custom.contains(item, call));
            if (found != null) return EppValue.bool(found);
        }

        throw error("TypeError", c.at(),
            withArticle(container.typeName()) + " cannot contain things.",
            "Use 'contains' with a list, a grid, or text.");
    }

    private EppValue evalCompare(Expr.Compare c) {
        EppValue left = eval(c.left());
        EppValue right = eval(c.right());

        // "flag is true or other_flag": a lone boolean after a comparison stands on its own.
        if (c.implicit() && right.isBoolean() && !left.isBoolean()) {
            return right;
        }

        boolean result;

        switch (c.op()) {
            case EQ -> result = left.equals(right);
            case GT -> result = requireNumber(left, c.at(), "'greater than'")
                > requireNumber(right, c.at(), "'greater than'");
            case GE -> result = requireNumber(left, c.at(), "'greater than or equal to'")
                >= requireNumber(right, c.at(), "'greater than or equal to'");
            case LE -> result = requireNumber(left, c.at(), "'less than or equal to'")
                <= requireNumber(right, c.at(), "'less than or equal to'");
            default -> result = requireNumber(left, c.at(), "'less than'")
                < requireNumber(right, c.at(), "'less than'");
        }

        return EppValue.bool(c.negated() ? !result : result);
    }

    private EppValue readInput(Expr.ReadInput r) {
        if (r.prompt() != null) {
            System.out.print(eval(r.prompt()));
        }
        System.out.flush();

        String line;

        try {
            if (stdin == null) {
                stdin = new BufferedReader(new InputStreamReader(System.in));
            }
            line = stdin.readLine();
        } catch (IOException e) {
            line = null;
        }

        if (line == null) {
            throw error("InputError", r.at(),
                "There is no more input to read.",
                "Provide input when running, or check how many times you ask for it.");
        }

        if (r.kind().equals("line")) {
            return EppValue.string(line);
        }

        try {
            return EppValue.number(Double.parseDouble(line.trim()));
        } catch (NumberFormatException e) {
            throw error("ValueError", r.at(),
                "'" + line + "' is not a number.",
                "Type digits like 42 or 3.5.");
        }
    }

    //arithmatic is left to right
    private EppValue arithmetic(Token op, EppValue left, EppValue right) {
        if (left.isNative() || right.isNative()) {
            EppValue custom = left.isNative() ? left : right;

            // Some custom values (like arrays) know how to do math themselves.
            Call call = new Call(op.value, op, sourceLines, List.of(left, right));
            EppValue done = nativeAction(op, () ->
                custom.asNative().arithmetic(op.type.name().toLowerCase(java.util.Locale.ROOT), left, right, call));
            if (done != null) return done;

            throw error("TypeError", op,
                withArticle(custom.typeName()) + " cannot be used with '" + op.value + "'.",
                "Use its properties or methods instead.");
        }

        if (left.isObject() || right.isObject()) {
            throw error("TypeError", op,
                "Essays cannot be used with '" + op.value + "'.",
                "Call one of the essay's methods instead.");
        }

        if (left.isScalar() && right.isScalar()) {
            return scalarOperation(op, left, right);
        }

        if ((left.isList() && right.isGrid()) || (left.isGrid() && right.isList())) {
            throw error("TypeError", op,
                "You cannot combine a list and a grid with '" + op.value + "'.",
                "Use two lists, two grids, or one of them with a single value.");
        }

        if (left.isGrid() || right.isGrid()) {
            return gridOperation(op, left, right);
        }

        List<EppValue> result = new ArrayList<>();

        if (left.isList() && right.isList()) {
            List<EppValue> a = left.asList();
            List<EppValue> b = right.asList();

            if (a.size() != b.size()) {
                throw error("ValueError", op,
                    "Lists must be the same length to use '" + op.value + "' (" + a.size() + " and " + b.size() + ").",
                    "Use lists of equal length, or a single value on one side.");
            }

            for (int i = 0; i < a.size(); i++) result.add(arithmetic(op, a.get(i), b.get(i)));
        } else if (left.isList()) {
            for (EppValue item : left.asList()) result.add(arithmetic(op, item, right));
        } else {
            for (EppValue item : right.asList()) result.add(arithmetic(op, left, item));
        }

        return EppValue.list(result);
    }

    private EppValue gridOperation(Token op, EppValue left, EppValue right) {
        EppGrid shape = left.isGrid() ? left.asGrid() : right.asGrid();

        if (left.isGrid() && right.isGrid()) {
            EppGrid a = left.asGrid();
            EppGrid b = right.asGrid();

            if (a.rows != b.rows || a.cols != b.cols) {
                throw error("ValueError", op,
                    "Grids must be the same size to use '" + op.value + "'.",
                    "Use grids with the same number of rows and columns.");
            }
        }

        EppGrid result = new EppGrid(shape.rows, shape.cols, EppValue.number(0));

        for (int i = 0; i < shape.size(); i++) {
            EppValue a = left.isGrid() ? left.asGrid().getFlat(i) : left;
            EppValue b = right.isGrid() ? right.asGrid().getFlat(i) : right;
            result.setFlat(i, arithmetic(op, a, b));
        }

        return EppValue.grid(result);
    }
    
    private EppValue scalarOperation(Token op, EppValue left, EppValue right) {
        if (op.type == TokenType.PLUS && (left.isString() || right.isString())) {
            return EppValue.string(left.toString() + right);
        }

        // Binary mathematical operations.
        if (!left.isNumber() || !right.isNumber()) {
            throw error("TypeError", op,
                "You cannot use '" + op.value + "' with a " + left.typeName() + " and a " + right.typeName() + ".",
                "Use numbers for arithmetic. Use 'plus' to join text.");
        }

        double a = left.asNumber();
        double b = right.asNumber();

        double result = switch (op.type) {
            case PLUS -> a + b;
            case MINUS -> a - b;
            case TIMES -> a * b;

            case OVER -> {
                if (b == 0) {
                    throw error("MathError", op,
                        "Division by zero is forbidden in polite company.",
                        "Make sure the number after 'over' is not 0.");
                }
                yield a / b;
            }

            case POWER -> Math.pow(a, b);

            case MODULO -> {
                if (b == 0) {
                    throw error("MathError", op,
                        "Modulo by zero makes no sense.",
                        "Make sure the number after 'modulo' is not 0.");
                }
                yield a % b;
            }

            case ROOT -> {
                if (b == 0) {
                    throw error("MathError", op,
                        "Cannot take the 0th root of a number.",
                        "Use a non-zero root like '4 root 2'.");
                }

                if (a < 0 && b % 2 == 0) {
                    throw error("MathError", op,
                        "Even roots of negative numbers require imaginary math, which is against English++ rules.",
                        "Use a positive number before 'root'.");
                }

                yield a < 0 ? -Math.pow(-a, 1.0 / b) : Math.pow(a, 1.0 / b);
            }

            default -> throw error("SyntaxError", op,
                "Unknown math operator '" + op.value + "'.",
                "Use plus, minus, times, over, power, modulo, or root.");
        };

        return EppValue.number(result);
    }


    private double requireNumber(EppValue value, Token at, String what) {
        if (!value.isNumber()) {
            throw error("TypeError", at,
                what + " must be a number, but found a " + value.typeName() + ".",
                "Use a number here.");
        }
        return value.asNumber();
    }

    private int checkedIndex(EppValue indexValue, int size, Token at, boolean allowEnd) {
        double number = requireNumber(indexValue, at, "An index");

        if (!Double.isFinite(number) || number != Math.floor(number)) {
            throw error("ValueError", at,
                "Indexes must be whole numbers.",
                "Use an integer index, starting at 0.");
        }

        int maximum = allowEnd ? size : size - 1;

        if (number < 0 || number > maximum) {
            throw error("IndexError", at,
                "Index " + (long) number + " is out of range.",
                size == 0 && !allowEnd
                    ? "This collection is empty."
                    : "Choose an index from 0 through " + maximum + ".");
        }

        return (int) number;
    }
}
