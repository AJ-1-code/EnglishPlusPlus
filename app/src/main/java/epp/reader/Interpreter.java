package epp.reader;

import java.io.IOException;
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
import epp.runtime.Guts.Environment;
import epp.runtime.Guts.EppClass;
import epp.runtime.Guts.EppObject;
import epp.runtime.Guts.Module;
import epp.runtime.Guts.Signals;
import epp.token.Token;
import epp.token.Token.TokenType;
import epp.value.EppValue.EppType;
import epp.value.EppValue;

public class Interpreter {
    // this is where the programs actually happen. 
    private static final int MAX_CALL_DEPTH = 3000;
    private final Module main;
    private Module current;
    private String[] sourceLines;
    private Map<String, EppClass> classes;
    private Environment env;
    private EppObject self = null;
    private int callDepth = 0;
    private final ArrayList<EppObject> liveObjects = new ArrayList<>();
    private final ArrayList<EppObject> temporaries = new ArrayList<>();

    public Interpreter(Module main) {
        this.main = main;
        switchTo(main);
        this.env = main.globals();
    }

    private Module switchTo(Module module) {
        Module previous = current;

        current = module;
        sourceLines = module.sourceLines();
        classes = module.classes();

        return previous;
    }

    public void run() {
        // System.out.println("run called");
        EppError failure = null;

        main.setState(Module.State.READY);

        try {
            for (Stmt statement : main.program().statements()) {
                exec(statement);
            }
        } catch (EppError error) {
            failure = error;
        } catch (Signals.End end) {
        }

        List<EppObject> open = new ArrayList<>(liveObjects);

        for (int i = open.size() - 1; i >= 0; i--) {
            try {
                closeObject(open.get(i));
            } catch (EppError error) {
                if (failure == null) {
                    failure = error;
                }
            }
        }

        System.out.flush();

        if (failure != null) {
            throw failure;
        }
    }

    private void release(int mark, boolean completed) {
        // clean up medium objects.
        EppError problem = null;

        for (int i = temporaries.size() - 1; i >= mark; i--) {
            EppObject object = temporaries.get(i);

            if (object.isReturning()) {
                continue;
            }

            temporaries.remove(i);

            if (object.isKept()) {
                liveObjects.add(object);
                continue;
            }

            try {
                closeObject(object);
            } catch (EppError error) {
                if (!completed) {
                    error.printReport();
                } else if (problem == null) {
                    problem = error;
                }
            }
        }

        if (problem != null) {
            throw problem;
        }
    }

    private EppValue keep(EppValue value) {
        if (value.isObject()) {
            value.asObject().keep();
        }

        return value;
    }

    private EppValue stored(EppValue value) {
        return keep(value).copyForAssignment();
    }

    private EppError error(String type, Token at, String message, String suggestion) {
        return new EppError(type, at, sourceLines, message, suggestion).inFile(current.displayName());
    }

    private void execCite(Stmt.Cite cite) {
        Module module = cite.module();

        loadModule(module, cite.at());

        for (String name : module.sharedConstants()) {
            EppValue value = module.globals().getHere(name);

            if (value != null) {
                env.define(name, value.copyForAssignment(), true);
            }
        }

        for (String name : module.sharedClasses()) {
            EppClass shared = module.classes().get(name);

            if (shared == null) {
                continue;
            }

            EppClass existing = classes.get(name);

            if (existing != null && existing != shared) {
                throw error("CiteError", cite.at(), "There is already an essay about '" + name + "', so '" + module.name() + "' can't share its own.", "Rename one of the essays.");
            }

            classes.put(name, shared);
        }
    }

    private void loadModule(Module module, Token at) {
        switch (module.state()) {
            case READY: {
                return;
            }

            case LOADING: {
                throw error("CiteError", at, "The library '" + module.name() + "' is still loading.", "Libraries can't cite each other in a circle.");
            }

            case FAILED: {
                throw error("CiteError", at, "The library '" + module.name() + "' failed to load earlier.", "Fix the error in that library first.");
            }

            default: {
                break;
            }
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
            String where;

            if (citedFrom != null) {
                where = " of " + citedFrom;
            } else {
                where = "";
            }

            throw e.addContext("while loading library '" + module.name() + "', cited on line " + at.line + where);
        } finally {
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }

    private EppValue callFunction(Expr.Call call, List<EppValue> args) {
        epp.lib.Loading.FunctionRef function = call.function();
        Stmt.MethodDef definition = function.definition();
        Module module = function.module();

        if (module.state() != Module.State.READY && module.state() != Module.State.LOADING) {
            throw error("CiteError", call.at(), "The library that defines '" + function.name() + "' has not been loaded.", "Add 'cite " + module.name() + ".' at the top of your file.");
        }

        if (callDepth >= MAX_CALL_DEPTH) {
            throw error("RecursionError", call.at(), "'" + function.name() + "' called itself too many times.", "Make sure the function eventually stops calling itself.");
        }

        EppType[] types = argumentTypes(call.args());
        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(module);

        env = new Environment(module.globals());
        self = null;
        callDepth++;

        try {
            for (int i = 0; i < args.size(); i++) {
                bind(definition, call.args(), types, args, i);
            }

            exec(definition.body());

            return EppValue.NOTHING;
        } catch (Signals.GiveBack result) {
            return received(result.value);
        } finally {
            callDepth--;
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }

    private void exec(Stmt statement) {
        // do NOT put a catch in here. give back and leave fly through as exceptions
        // and catching them made everything slow.
        int mark = temporaries.size();
        boolean completed = false;

        try {
            run(statement);
            completed = true;
        } finally {
            if (temporaries.size() > mark) {
                release(mark, completed);
            }
        }
    }

    private void run(Stmt statement) {
        if (statement instanceof Stmt.Block) {
            Stmt.Block b = (Stmt.Block) statement;

            execBlock(b);
        } else if (statement instanceof Stmt.Print) {
            Stmt.Print p = (Stmt.Print) statement;

            System.out.println(eval(p.value()));
        } else if (statement instanceof Stmt.Write) {
            Stmt.Write c = (Stmt.Write) statement;

            System.out.print(eval(c.value()));
        } else if (statement instanceof Stmt.Wipe) {
            Stmt.Wipe wipe = (Stmt.Wipe) statement;

            wipeScreen();
        } else if (statement instanceof Stmt.Debug) {
            Stmt.Debug d = (Stmt.Debug) statement;

            execDebug(d);
        } else if (statement instanceof Stmt.Declare) {
            Stmt.Declare d = (Stmt.Declare) statement;

            declare(d, null);
        } else if (statement instanceof Stmt.Assign) {
            Stmt.Assign a = (Stmt.Assign) statement;

            execAssign(a);
        } else if (statement instanceof Stmt.FieldAssign) {
            Stmt.FieldAssign f = (Stmt.FieldAssign) statement;

            execFieldAssign(f);
        } else if (statement instanceof Stmt.Mutate) {
            Stmt.Mutate m = (Stmt.Mutate) statement;

            execMutate(m);
        } else if (statement instanceof Stmt.ListOp) {
            Stmt.ListOp l = (Stmt.ListOp) statement;

            execListOp(l);
        } else if (statement instanceof Stmt.ExprStmt) {
            Stmt.ExprStmt e = (Stmt.ExprStmt) statement;

            eval(e.expr());
        } else if (statement instanceof Stmt.If) {
            Stmt.If i = (Stmt.If) statement;

            execIf(i);
        } else if (statement instanceof Stmt.Check) {
            Stmt.Check c = (Stmt.Check) statement;

            execCheck(c);
        } else if (statement instanceof Stmt.Cite) {
            Stmt.Cite c = (Stmt.Cite) statement;

            execCite(c);
        } else if (statement instanceof Stmt.IndexSet) {
            Stmt.IndexSet s = (Stmt.IndexSet) statement;

            execIndexSet(s);
        } else if (statement instanceof Stmt.FunctionDef) {
            Stmt.FunctionDef f = (Stmt.FunctionDef) statement;
        } else if (statement instanceof Stmt.Share) {
            Stmt.Share s = (Stmt.Share) statement;
        } else if (statement instanceof Stmt.Ext) {
            Stmt.Ext x = (Stmt.Ext) statement;

            execExt(x);
        } else if (statement instanceof Stmt.While) {
            Stmt.While w = (Stmt.While) statement;

            execWhile(w);
        } else if (statement instanceof Stmt.ForEach) {
            Stmt.ForEach f = (Stmt.ForEach) statement;

            execForEach(f);
        } else if (statement instanceof Stmt.ForRange) {
            Stmt.ForRange f = (Stmt.ForRange) statement;

            execForRange(f);
        } else if (statement instanceof Stmt.Leave) {
            Stmt.Leave l = (Stmt.Leave) statement;

            throw new Signals.Leave();
        } else if (statement instanceof Stmt.Skip) {
            Stmt.Skip s = (Stmt.Skip) statement;

            throw new Signals.Skip();
        } else if (statement instanceof Stmt.GiveBack) {
            Stmt.GiveBack g = (Stmt.GiveBack) statement;

            execGiveBack(g);
        } else if (statement instanceof Stmt.Try) {
            Stmt.Try t = (Stmt.Try) statement;

            execTry(t);
        } else if (statement instanceof Stmt.ClassDef) {
            Stmt.ClassDef c = (Stmt.ClassDef) statement;

            execClassDef(c);
        } else if (statement instanceof Stmt.Close) {
            Stmt.Close c = (Stmt.Close) statement;

            execClose(c);
        } else if (statement instanceof Stmt.Wait) {
            Stmt.Wait wait = (Stmt.Wait) statement;

            execWait(wait);
        } else if (statement instanceof Stmt.End) {
            Stmt.End end = (Stmt.End) statement;

            throw new Signals.End();
        }

        //System.out.println("running " + statement.getClass().getSimpleName());
    }

    private void wipeScreen() {
        System.out.flush();

        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            System.out.print("\033[H\033[2J");
            System.out.flush();

            return;
        }

        try {
            new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            System.out.print("\033[H\033[2J");
        }
    }

    private void execGiveBack(Stmt.GiveBack g) {
        if (g.value() == null) {
            throw new Signals.GiveBack(EppValue.NOTHING);
        }

        EppValue value = eval(g.value()).copyForAssignment();

        if (value.isObject() && temporaries.contains(value.asObject())) {
            value.asObject().setReturning(true);
        }

        throw new Signals.GiveBack(value);
    }

    private EppValue received(EppValue value) {
        if (value.isObject()) {
            value.asObject().setReturning(false);
        }

        return value;
    }

    private void execBlock(Stmt.Block block) {
        if (!block.scoped()) {
            for (Stmt s : block.statements()) {
                exec(s);
            }

            return;
        }

        Environment saved = env;

        env = new Environment(saved);

        try {
            for (Stmt s : block.statements()) {
                exec(s);
            }
        } finally {
            env = saved;
        }
    }

    private void execWait(Stmt.Wait stmt) {
        EppValue duration = eval(stmt.value());

        if (!duration.isNumber()) {
            throw error("TypeError", stmt.at(), "Wait requires a number.", "Provide a duration in milliseconds.");
        }

        long milliseconds = (long) duration.asNumber();

        if (milliseconds < 0) {
            throw error("ValueError", stmt.at(), "Wait duration cannot be negative.", "Provide zero or a positive number of milliseconds.");
        }

        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void execDebug(Stmt.Debug d) {
        EppValue value = eval(d.value());
        String label;

        if (d.value() instanceof Expr.Variable v) {
            label = v.name() + " ";
        } else {
            label = "";
        }

        System.out.println("[debug] " + label + "(" + value.typeName() + "): " + value);
    }

    private void declare(Stmt.Declare d, EppValue override) {
        
        Token at = d.at();

        if (env.declaredHere(d.name())) {
            if (env.isConstantHere(d.name())) {
                throw error("ImmutabilityError", at, "You declared 'the " + d.name() + "' as definitive, so its contents cannot be changed.", "Declare it with 'a' or 'an' if you plan to change it later.");
            }

            throw error("GrammarError", at, "'" + d.name() + "' has already been introduced in this block!", "To update it, write '" + d.name() + " equals ...' without an article.");
        }

        EppValue value;
        //System.out.println("declaring " + d.name());

        if (override != null) {
            value = override;
        } else {
            if (d.init() == null) {
                value = d.type().defaultValue();
            } else {
                value = eval(d.init());
            }
        }

        if (d.type() != null) {
            requireType(value, d.type(), d.name(), at);
        }

        env.define(d.name(), stored(value), d.constant(), d.type());
    }

    private void requireType(EppValue value, EppType type, String name, Token at) {
        if (type.accepts(value)) {
            return;
        }

        throw error("TypeError", at, "'" + name + "' holds " + article(type.word()) + " " + type.word() + ", so it can't take '" + value + "' (" + value.typeName() + ").", "Convert it on purpose with 'as " + type.word() + "'.");
    }

    private static String article(String noun) {
        if ("aeiou".indexOf(noun.charAt(0)) >= 0) {
            return "an";
        } else {
            return "a";
        }
    }

    private EppValue cast(Expr.Cast c) {
        EppValue value = eval(c.value());
        EppValue converted = c.type().convert(value);

        if (converted == null) {
            throw error("TypeError", c.at(), "I can't turn '" + value + "' (" + value.typeName() + ") into " + article(c.type().word()) + " " + c.type().word() + ".", "Use a value that reads as " + article(c.type().word()) + " " + c.type().word() + ".");
        }

        return converted;
    }

    private void execMutate(Stmt.Mutate m) {
        // inc dec sub mul div pow mod and add, which is also a list thing. TODO make add work more consistantly some lines get mistaken if not created as int.
        checkMutable(m.target(), m.at());
        EppValue current = eval(m.target());
        boolean adding = m.verb().equals("add");

        if (current.isObject()) {
            throw error("TypeError", m.operator(), "You can't use '" + m.operator().value + "' on an essay.", "Change one of its fields, like: my thing's x " + m.operator().value + " ...");
        }

        EppValue change = eval(m.value());

        if (adding && current.container() != null) {
            EppNative container = current.container();
            Call call = new Call("add", m.operator(), sourceLines, List.of(keep(change)));

            if (nativeAction(m.operator(), () -> container.change("add", call))) {
                return;
            }
        }

        store(m.target(), arithmetic(m.operator(), current, change), m.operator());
    }

    private void store(Expr target, EppValue value, Token at) {
        if (target instanceof Expr.Variable v) {
            assign(v.name(), value, at);
        } else if (target instanceof Expr.Field f) {
            assignField(eval(f.object()), f.object(), f.name(), value, at);
        } else {
            throw error("SyntaxError", at, "Only a variable or a field can be changed this way.", "Write: <name> " + at.value + " ...");
        }
    }

    private void assign(String name, EppValue value, Token at) {
        // TODO typo in a name just makes a new variable lol. maybe warn someday? ooh built in autocorrect feauture. 
        Environment owner = env.owner(name);

        if (owner == null) {
            env.define(name, stored(value), false);
            return;
        }

        if (owner.isConstantHere(name)) {
            throw error("ImmutabilityError", at, "You declared 'the " + name + "' as definitive, so it cannot be changed.", "Declare it with 'a' or 'an' if you plan to change it later.");
        }

        EppType type = owner.typeHere(name);

        if (type != null) {
            requireType(value, type, name, at);
        }

        owner.setHere(name, stored(value));
    }

    private void execAssign(Stmt.Assign a) {
        assign(a.name(), eval(a.value()), a.at());
    }

    private void execFieldAssign(Stmt.FieldAssign f) {
        EppValue holder = eval(f.object());

        if (holder.isNative()) {
            EppNative custom = holder.asNative();
            EppValue value = stored(eval(f.value()));
            Call call = new Call(f.field(), f.at(), sourceLines, List.of(value));
            boolean found = nativeAction(f.at(), () -> custom.setProperty(f.field(), value, call));

            if (!found) {
                throw error("ReferenceError", f.at(), withArticle(custom.typeName()) + " has no property called '" + f.field() + "'.", "Check the spelling of the property name.");
            }

            return;
        }

        assignField(holder, f.object(), f.field(), eval(f.value()), f.at());
    }

    private void assignField(EppValue holder, Expr object, String name, EppValue value, Token at) {
        if (holder.isNative()) {
            EppNative custom = holder.asNative();
            Call call = new Call(name, at, sourceLines, List.of(value));

            if (!nativeAction(at, () -> custom.setProperty(name, stored(value), call))) {
                throw error("ReferenceError", at, withArticle(custom.typeName()) + " has no property called '" + name + "'.", "Check the spelling of the property name.");
            }

            return;
        }

        Environment fields = requireObject(holder, object, "change a field of").getFields();

        if (!fields.declaredHere(name)) {
            throw error("ReferenceError", at, "This essay has no field called '" + name + "'.", "Fields are declared in the 'header:' section.");
        }

        if (fields.isConstantHere(name)) {
            throw error("ImmutabilityError", at, "The field '" + name + "' was declared with 'the', so it cannot be changed.", "Declare it with 'a' or 'an' if it needs to change.");
        }

        EppType type = fields.typeHere(name);

        if (type != null) {
            requireType(value, type, name, at);
        }

        fields.setHere(name, stored(value));
    }

    private void checkMutable(Expr target, Token at) {
        if (target instanceof Expr.Variable v) {
            Environment owner = env.owner(v.name());

            if (owner != null && owner.isConstantHere(v.name())) {
                throw error("ImmutabilityError", at, "You declared 'the " + v.name() + "' as definitive, so its contents cannot be changed.", "Declare it with 'a' or 'an' if you plan to modify it.");
            }
        } else if (target instanceof Expr.Field f) {
            EppValue holder = eval(f.object());

            if (holder.isNative()) {
                return;
            }

            EppObject object = requireObject(holder, f.object(), "change a field of");

            if (object.getFields().isConstantHere(f.name())) {
                throw error("ImmutabilityError", at, "The field '" + f.name() + "' was declared with 'the', so its contents cannot be changed.", "Declare it with 'a' or 'an' in the header.");
            }
        }
    }

    private void execListOp(Stmt.ListOp op) {
        checkMutable(op.target(), op.at());
        EppValue value = eval(op.target());
        String verb;

        switch (op.kind()) {
            case ADD: {
                verb = "add";
                break;
            }

            case REMOVE_VALUE: {
                verb = "remove";
                break;
            }

            case REMOVE_AT: {
                verb = "remove item";
                break;
            }

            case INSERT: {
                verb = "insert";
                break;
            }

            case CLEAR: {
                verb = "clear";
                break;
            }

            case SET: {
                verb = "set";
                break;
            }

            case SET_CELL: {
                verb = "set cell";
                break;
            }

            default: {
                throw new IllegalStateException("how did we even get here");
            }
        }

        List<EppValue> args = new ArrayList<>(3);

        if (op.a() != null) {
            args.add(keep(eval(op.a())));
        }

        if (op.b() != null) {
            args.add(keep(eval(op.b())));
        }

        if (op.c() != null) {
            args.add(keep(eval(op.c())));
        }

        EppNative container = value.container();
        Call call = new Call(verb, op.at(), sourceLines, args);

        if (container != null && nativeAction(op.at(), () -> container.change(verb, call))) {
            return;
        }

        String hint;

        if (verb.equals("set cell")) {
            hint = "For lists, write: my list set 0 to 5.";
        } else {
            hint = "Use it on a list.";
        }

        throw error("TypeError", op.at(), "'" + verb + "' doesn't work on " + article(value.typeName()) + " " + value.typeName() + ".", hint);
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
            } catch (Signals.Leave leave) {
                break;
            }
        }
    }

    private void execForEach(Stmt.ForEach loop) {
        EppValue iterable = eval(loop.iterable());
        List<EppValue> items = null;

        if (iterable.isString()) {
            items = new ArrayList<>();

            for (char c : iterable.asString().toCharArray()) {
                items.add(EppValue.string(String.valueOf(c)));
            }
        } else if (iterable.container() != null) {
            EppNative container = iterable.container();
            Call call = new Call("items", loop.at(), sourceLines, List.of());

            items = nativeAction(loop.at(), () -> container.items(call));
        }

        if (items == null) {
            throw error("TypeError", loop.at(), "You can only loop over a collection or text, not a " + iterable.typeName() + ".", "Write: for each in my list do ... done.");
        }

        for (EppValue item : items) {
            if (runLoopBody(loop.body(), loop.variable(), item.copyForAssignment())) {
                break;
            }
        }
    }

    private void execForRange(Stmt.ForRange loop) {
        double from = requireNumber(eval(loop.from()), loop.at(), "The start of a counting loop");
        double to = requireNumber(eval(loop.to()), loop.at(), "The end of a counting loop");
        double step;

        if (loop.step() == null) {
            step = 1;
        } else {
            step = requireNumber(eval(loop.step()), loop.at(), "The step of a counting loop");
        }

        if (step == 0) {
            throw error("ValueError", loop.at(), "A counting loop with a step of 0 would never end.", "Use a non-zero step, like 'by 1' or 'by -1'.");
        }

        for (double i = from; true; i += step) {
            if (step > 0) {
                if (i > to) {
                    break;
                }
            } else {
                if (i < to) {
                    break;
                }
            }

            if (runLoopBody(loop.body(), loop.variable(), EppValue.number(i))) {
                break;
            }
        }
    }

    private boolean runLoopBody(Stmt body, String variable, EppValue value) {
        Environment saved = env;

        env = new Environment(saved);
        env.define(variable, value, true);

        try {
            exec(body);
        } catch (Signals.Skip skip) {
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
            if (t.catchBody() == null) {
                throw failure;
            }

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
            throw error("GrammarError", c.at(), "There is already an essay about '" + c.name() + "'.", "Pick a different name.");
        }

        Map<String, Stmt.MethodDef> methods = new HashMap<>();

        for (Stmt.MethodDef m : c.methods()) {
            if (methods.put(m.name(), m) != null) {
                throw error("GrammarError", m.at(), "The method '" + m.name() + "' is defined twice.", "Give each method a different name.");
            }
        }

        classes.put(c.name(), new EppClass(c.name(), c.header(), methods, c.closing(), env, current));
    }

    private EppValue instantiate(Expr.NewObject n) {
        // System.out.println("new " + n.className() + " created");
        EppClass eppClass = classes.get(n.className());

        if (eppClass == null) {
            throw error("ReferenceError", n.at(), "The essay about '" + n.className() + "' has not been defined yet.", "Define it before creating one.");
        }

        List<Stmt.Declare> properties = new ArrayList<>();

        for (Stmt s : eppClass.header().statements()) {
            if (s instanceof Stmt.Declare d) {
                properties.add(d);
            }
        }

        if (n.args().size() > properties.size()) {
            throw error("ArityError", n.at(), "An essay about " + n.className() + " has " + properties.size() + " field(s) to fill in, but you gave " + n.args().size() + " value(s).", "Pass at most one value per field, in the order the header declares them.");
        }

        Map<String, EppValue> given = new HashMap<>();

        for (int i = 0; i < n.args().size(); i++) {
            String name = n.names().get(i);
            String wanted = name;

            if (name == null) {
                name = properties.get(i).name();
            } else if (properties.stream().noneMatch(p -> p.name().equals(wanted))) {
                throw error("ReferenceError", n.at(), "An essay about " + n.className() + " has no property called '" + name + "'.", "Its properties are declared in 'header:'.");
            }

            if (given.put(name, eval(n.args().get(i))) != null) {
                throw error("ArityError", n.at(), "The property '" + name + "' was given two values.", "Give each property one value.");
            }
        }

        EppObject object = new EppObject(eppClass);
        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(eppClass.module());

        env = object.getFields();
        self = object;

        try {
            for (Stmt s : eppClass.header().statements()) {
                if (s instanceof Stmt.Declare d) {
                    declare(d, given.get(d.name()));
                } else {
                    exec(s);
                }
            }
        } finally {
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }

        temporaries.add(object);

        return EppValue.object(object);
    }

    private EppType[] argumentTypes(List<Expr> args) {
        EppType[] types = null;

        for (int i = 0; i < args.size(); i++) {
            EppType type = typeOfExpression(args.get(i));

            if (type == null) {
                continue;
            }

            if (types == null) {
                types = new EppType[args.size()];
            }

            types[i] = type;
        }

        return types;
    }

    private EppType typeOfExpression(Expr expression) {
        if (expression instanceof Expr.Variable v) {
            Environment owner = env.owner(v.name());

            if (owner == null) {
                return null;
            } else {
                return owner.typeHere(v.name());
            }
        }

        if (expression instanceof Expr.Field f && f.object() instanceof Expr.Variable v) {
            EppValue holder = env.find(v.name());

            if (holder != null && holder.isObject()) {
                return holder.asObject().getFields().typeHere(f.name());
            } else {
                return null;
            }
        }

        if (expression instanceof Expr.Cast c) {
            return c.type();
        } else {
            return null;
        }
    }

    private void bind(Stmt.MethodDef method, List<Expr> expressions, EppType[] inherited, List<EppValue> args, int i) {
        String name = method.params().get(i);
        EppType type = method.types().get(i);

        if (type != null) {
            requireType(args.get(i), type, name, expressions.get(i).at());
        } else if (inherited != null) {
            type = inherited[i];
        }

        env.define(name, args.get(i).copyForAssignment(), false, type);
    }

    private EppValue callMethod(Expr.MethodCall site, EppObject object, List<EppValue> args) {
        Token at = site.at();
        String name = site.method();
        Stmt.MethodDef method = object.getEppClass().methods().get(name);

        if (method == null) {
            throw error("ReferenceError", at, "An essay about " + object.getEppClass().name() + " doesn't know how to '" + name + "'.", "Define it in the 'body:' section with: to " + name + " use ... do ... done.");
        }

        if (method.params().size() != args.size()) {
            String hint2;

            if (method.params().isEmpty()) {
                hint2 = "Call it on its own.";
            } else {
                hint2 = "Call it with: " + name + " " + String.join(", ", method.params()) + ".";
            }

            throw error("ArityError", at, "'" + name + "' needs " + method.params().size() + " value(s), but you gave " + args.size() + ".", hint2);
        }

        if (callDepth >= MAX_CALL_DEPTH) {
            throw error("RecursionError", at, "'" + name + "' called itself too many times.", "Make sure the method eventually stops calling itself.");
        }

        EppType[] types = argumentTypes(site.args());
        Environment savedEnv = env;
        EppObject savedSelf = self;
        Module savedModule = switchTo(object.getEppClass().module());

        env = new Environment(object.getFields());
        self = object;
        callDepth++;

        try {
            for (int i = 0; i < args.size(); i++) {
                bind(method, site.args(), types, args, i);
            }

            exec(method.body());

            return EppValue.NOTHING;
        } catch (Signals.GiveBack result) {
            return received(result.value);
        } finally {
            callDepth--;
            env = savedEnv;
            self = savedSelf;
            switchTo(savedModule);
        }
    }

    private void closeObject(EppObject object) {
    
        if (object.isClosed()) {
            return;
        }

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

    private EppObject requireObject(EppValue value, Expr expression, String action) {
        if (!value.isObject()) {
            throw error("TypeError", expression.at(), "You can only " + action + " an essay, but this is a " + value.typeName() + ".", "Create one with: a my thing equals essay about <name>.");
        }

        return value.asObject();
    }

    private EppValue eval(Expr expression) {
        
        if (expression instanceof Expr.Literal) {
            Expr.Literal l = (Expr.Literal) expression;

            return l.value();
        } else if (expression instanceof Expr.Variable) {
            Expr.Variable v = (Expr.Variable) expression;

            return lookup(v.at(), v.name());
        } else if (expression instanceof Expr.SelfRef) {
            Expr.SelfRef s = (Expr.SelfRef) expression;

            if (self == null) {
                throw error("ReferenceError", s.at(), "'it' only means something inside an essay's method.", "Use 'it' inside 'to ... do ... stop.'.");
            }

            return EppValue.object(self);
        } else if (expression instanceof Expr.Binary) {
            Expr.Binary b = (Expr.Binary) expression;

            return arithmetic(b.at(), eval(b.left()), eval(b.right()));
        } else if (expression instanceof Expr.Collection) {
            Expr.Collection l = (Expr.Collection) expression;

            return evalCollection(l);
        } else if (expression instanceof Expr.Shaped) {
            Expr.Shaped a = (Expr.Shaped) expression;

            return evalShaped(a);
        } else if (expression instanceof Expr.Cast) {
            Expr.Cast cast = (Expr.Cast) expression;

            return cast(cast);
        } else if (expression instanceof Expr.BitNot) {
            Expr.BitNot n = (Expr.BitNot) expression;

            return EppValue.number(~wholeNumber(eval(n.value()), n.at(), "'bit not'"));
        } else if (expression instanceof Expr.ItemOf) {
            Expr.ItemOf i = (Expr.ItemOf) expression;

            return element(i.at(), eval(i.target()), eval(i.index()), null);
        } else if (expression instanceof Expr.Get) {
            Expr.Get g = (Expr.Get) expression;
            EppValue col2;

            if (g.col() == null) {
                col2 = null;
            } else {
                col2 = eval(g.col());
            }

            return element(g.at(), eval(g.target()), eval(g.index()), col2);
        } else if (expression instanceof Expr.LengthOf) {
            Expr.LengthOf l = (Expr.LengthOf) expression;

            return evalLength(l);
        } else if (expression instanceof Expr.Contains) {
            Expr.Contains c = (Expr.Contains) expression;

            return evalContains(c);
        } else if (expression instanceof Expr.Field) {
            Expr.Field f = (Expr.Field) expression;

            return evalField(f);
        } else if (expression instanceof Expr.MethodCall) {
            Expr.MethodCall m = (Expr.MethodCall) expression;
            EppValue holder = eval(m.object());
            EppNative container = holder.container();
            EppObject object;

            if (container != null) {
                object = null;
            } else {
                object = requireObject(holder, m.object(), "call a method on");
            }

            List<EppValue> args = new ArrayList<>(m.args().size());

            for (Expr arg : m.args()) {
                args.add(eval(arg));
            }

            if (object == null) {
                return callNativeMethod(m, container, args);
            } else {
                return callMethod(m, object, args);
            }
        } else if (expression instanceof Expr.NewObject) {
            Expr.NewObject n = (Expr.NewObject) expression;

            return instantiate(n);
        } else if (expression instanceof Expr.TypeOf) {
            Expr.TypeOf t = (Expr.TypeOf) expression;
            EppValue value = eval(t.target());
            EppType type = typeOfExpression(t.target());
            String typeName2;

            if (type != null) {
                typeName2 = type.word();
            } else {
                typeName2 = value.typeName();
            }

            return EppValue.string(typeName2);
        } else if (expression instanceof Expr.Compare) {
            Expr.Compare c = (Expr.Compare) expression;

            return evalCompare(c);
        } else if (expression instanceof Expr.Logic) {
            Expr.Logic l = (Expr.Logic) expression;
            boolean left = evalCondition(l.left());

            if (l.isAnd()) {
                return EppValue.bool(left && evalCondition(l.right()));
            }

            return EppValue.bool(left || evalCondition(l.right()));
        } else if (expression instanceof Expr.Not) {
            Expr.Not n = (Expr.Not) expression;

            return EppValue.bool(!evalCondition(n.inner()));
        } else if (expression instanceof Expr.Conditional) {
            Expr.Conditional c = (Expr.Conditional) expression;

            if (evalCondition(c.condition())) {
                return eval(c.whenTrue());
            } else {
                return eval(c.whenFalse());
            }
        } else if (expression instanceof Expr.Call) {
            Expr.Call c = (Expr.Call) expression;

            return evalCall(c);
        } else if (expression instanceof Expr.GetAt) {
            Expr.GetAt g = (Expr.GetAt) expression;

            return evalGetAt(g);
        } else if (expression instanceof Expr.Ext) {
            Expr.Ext e = (Expr.Ext) expression;

            return evalExt(e);
        } else {
            throw new IllegalStateException("no idea what to do with " + expression);
        }

        // System.out.println("eval: " + expression);
    }

    private EppValue lookup(Token at, String name) {
        EppValue value = env.find(name);

        if (value == null) {
            throw error("ReferenceError", at, "Unknown variable '" + name + "'.", "Introduce '" + name + "' before using it.");
        }

        return value;
    }

    private boolean evalCondition(Expr expression) {
        int mark = temporaries.size();
        EppValue value = eval(expression);

        if (temporaries.size() > mark) {
            release(mark, true);
        }

        if (!value.isBoolean()) {
            throw error("TypeError", expression.at(), "Expected a true-or-false condition, but found a " + value.typeName() + ".", "Use true, false, a boolean variable, or a comparison.");
        }

        return value.asBoolean();
    }

    private EppValue evalCall(Expr.Call c) {
        List<EppValue> args = new ArrayList<>();

        for (Expr argument : c.args()) {
            args.add(eval(argument));
        }

        if (!c.function().isEpp()) {
            args.forEach(this::keep);
        }

        if (c.function().isEpp()) {
            return callFunction(c, args);
        }

        String name = c.function().name();
        Call call = new Call(name, c.at(), sourceLines, args);
        EppValue result;

        try {
            result = c.function().invoke(call);
        } catch (EppError e) {
            throw e.inFile(current.displayName());
        } catch (RuntimeException e) {
            throw error("LibraryError", c.at(), "The library function '" + name + "' failed: " + e, "This is a problem inside the library, not in your program.");
        }

        if (result == null) {
            throw error("LibraryError", c.at(), "The library function '" + name + "' did not return a value.", "This is a problem inside the library, not in your program.");
        }

        return result;
    }

    private final class ExtContext implements epp.lib.Context {
        private final Token at;
        private final String name;

        ExtContext(Token at, String name) {
            this.at = at;
            this.name = name;
        }

        @Override
        public Token at() {
            return at;
        }

        @Override
        public EppValue eval(Expr expression) {
            return Interpreter.this.eval(expression);
        }

        @Override
        public <T> T nativeOf(Expr expression, Class<T> type) {
            EppValue value = Interpreter.this.eval(expression);

            if (value.isNative() && type.isInstance(value.asNative().handle())) {
                return type.cast(value.asNative().handle());
            }

            throw Interpreter.this.error("TypeError", at, "'" + name + "' doesn't work with a " + value.typeName() + ".", "Check which kind of value '" + name + "' is meant for.");
        }

        @Override
        public EppError error(String type, String message, String suggestion) {
            return Interpreter.this.error(type, at, message, suggestion);
        }
    }

    private static String withArticle(String noun) {
        boolean vowel = !noun.isEmpty() && "aeiou".indexOf(Character.toLowerCase(noun.charAt(0))) >= 0;
        String theWord;

        if (vowel) {
            theWord = "An ";
        } else {
            theWord = "A ";
        }

        return theWord + noun;
    }

    private EppValue evalExt(Expr.Ext e) {
        EppValue result = nativeAction(e.at(), () -> e.node().eval(new ExtContext(e.at(), e.name())));

        if (result == null) {
            throw error("LibraryError", e.at(), "The library syntax '" + e.name() + "' did not produce a value.", "This is a problem inside the library, not in your program.");
        }

        return result;
    }

    private void execExt(Stmt.Ext s) {
        nativeAction(s.at(), () -> {
            s.node().run(new ExtContext(s.at(), s.name()));
            return null;
        });
    }

    private <R> R nativeAction(Token at, java.util.function.Supplier<R> action) {
        try {
            return action.get();
        } catch (EppError e) {
            throw e.inFile(current.displayName());
        } catch (RuntimeException e) {
            throw error("LibraryError", at, "A library failed: " + e, "This is a problem inside the library, not in your program.");
        }
    }

    private EppValue callNativeMethod(Expr.MethodCall m, EppNative custom, List<EppValue> args) {
        args.forEach(this::keep);
        Call call = new Call(m.method(), m.at(), sourceLines, args);
        EppValue result = nativeAction(m.at(), () -> custom.callMethod(m.method(), call));

        if (result == null) {
            throw error("ReferenceError", m.at(), withArticle(custom.typeName()) + " has no method called '" + m.method() + "'.", "Check the spelling of the method name.");
        }

        return result;
    }

    private void execClose(Stmt.Close c) {
        EppValue target = eval(c.target());

        if (target.container() != null) {
            EppNative custom = target.container();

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

        if (holder.container() != null) {
            EppNative custom = holder.container();
            Call call = new Call(f.name(), f.at(), sourceLines, List.of());
            EppValue value = nativeAction(f.at(), () -> custom.getProperty(f.name(), call));

            if (value == null) {
                throw error("ReferenceError", f.at(), withArticle(custom.typeName()) + " has no property called '" + f.name() + "'.", "Check the spelling of the property name.");
            }

            return value;
        }

        EppObject object = requireObject(holder, f.object(), "read a field of");
        Environment fields = object.getFields();

        if (!fields.declaredHere(f.name())) {
            throw error("ReferenceError", f.at(), "This essay has no field called '" + f.name() + "'.", "Fields are declared in the 'header:' section.");
        }

        return fields.getHere(f.name());
    }

    private EppValue evalCollection(Expr.Collection c) {
        List<EppValue> items = new ArrayList<>(c.items().size());

        for (Expr item : c.items()) {
            items.add(stored(eval(item)));
        }

        Call call = new Call(c.word(), c.at(), sourceLines, items);

        return nativeAction(c.at(), () -> c.factory().create(call, items));
    }

    private EppValue evalShaped(Expr.Shaped s) {
        List<EppValue> dimensions = new ArrayList<>(s.dimensions().size());

        for (Expr dimension : s.dimensions()) {
            dimensions.add(eval(dimension));
        }

        List<EppValue> items = null;

        if (s.items() != null) {
            items = new ArrayList<>(s.items().size());

            for (Expr item : s.items()) {
                items.add(keep(eval(item)));
            }
        }

        EppValue fill;

        if (s.fill() == null) {
            fill = null;
        } else {
            fill = eval(s.fill());
        }

        Call call = new Call(s.word(), s.at(), sourceLines, dimensions);
        List<EppValue> values = items;

        return nativeAction(s.at(), () -> s.factory().create(call, dimensions, values, fill));
    }

    private EppValue evalGetAt(Expr.GetAt g) {
        EppValue current = eval(g.container());
        List<EppValue> indices = new ArrayList<>(g.indices().size());

        for (Expr index : g.indices()) {
            indices.add(eval(index));
        }

        int used = 0;

        while (used < indices.size()) {
            EppNative container = current.container();

            if (container == null) {
                current = element(g.at(), current, indices.get(used++), null);
                continue;
            }

            int take;

            if (container.positions() == 0) {
                take = indices.size() - used;
            } else {
                take = Math.min(container.positions(), indices.size() - used);
            }

            Call call = new Call("get at", g.at(), sourceLines, new ArrayList<>(indices.subList(used, used + take)));
            EppValue found = nativeAction(g.at(), () -> container.item(call));

            if (found == null) {
                throw error("TypeError", g.at(), withArticle(current.typeName()) + " can't be read with 'get at'.", "Check what operations it supports.");
            }

            current = found;
            used += take;
        }

        return current;
    }

    private void execIndexSet(Stmt.IndexSet s) {
        checkMutable(s.target(), s.at());
        EppValue current = eval(s.target());
        List<EppValue> indices = new ArrayList<>(s.indices().size());

        for (Expr index : s.indices()) {
            indices.add(eval(index));
        }

        EppValue value = stored(eval(s.value()));
        int used = 0;

        while (true) {
            EppNative container = current.container();

            if (container == null) {
                throw error("TypeError", s.at(), "'set at' needs a collection, not a " + current.typeName() + ".", "Write: my array set at using 1, 0 to 5.");
            }

            int remaining = indices.size() - used;
            int take;

            if (container.positions() == 0) {
                take = remaining;
            } else {
                take = Math.min(container.positions(), remaining);
            }

            Call call = new Call("set at", s.at(), sourceLines, new ArrayList<>(indices.subList(used, used + take)));

            if (take == remaining) {
                if (!nativeAction(s.at(), () -> container.setItem(value, call))) {
                    throw error("TypeError", s.at(), withArticle(current.typeName()) + " can't be changed with these positions.", "Give one position for a list, or a row and a column for a grid.");
                }

                return;
            }

            current = nativeAction(s.at(), () -> container.item(call));
            used += take;
        }
    }

    private EppValue element(Token at, EppValue container, EppValue index, EppValue col) {
        if (container.isString()) {
            String text = container.asString();
            int i = checkedIndex(index, text.length(), at, false);

            return EppValue.string(String.valueOf(text.charAt(i)));
        }

        EppNative custom = container.container();

        if (custom != null) {
            List<EppValue> position2;

            if (col == null) {
                position2 = List.of(index);
            } else {
                position2 = List.of(index, col);
            }

            Call call = new Call("item", at, sourceLines, position2);
            EppValue found = nativeAction(at, () -> custom.item(call));

            if (found != null) {
                return found;
            }
        }

        throw error("TypeError", at, "You can only pick items out of a collection or text, not a " + container.typeName() + ".", "Use a list, like: item 0 of my list.");
    }

    private EppValue evalLength(Expr.LengthOf l) {
        EppValue value = eval(l.target());

        if (value.isString()) {
            return EppValue.number(value.asString().length());
        }

        EppNative custom = value.container();

        if (custom != null) {
            Call call = new Call("length", l.at(), sourceLines, List.of());
            EppValue size = nativeAction(l.at(), () -> custom.length(call));

            if (size != null) {
                return size;
            }
        }

        throw error("TypeError", l.at(), withArticle(value.typeName()) + " has no length.", "Ask for the length of a collection or text.");
    }

    private EppValue evalContains(Expr.Contains c) {
        EppValue container = eval(c.container());
        EppValue item = eval(c.item());

        if (container.isString()) {
            if (!item.isString()) {
                throw error("TypeError", c.at(), "Text can only contain other text.", "Write: if my text contains \"abc\" print 1.");
            }

            return EppValue.bool(container.asString().contains(item.asString()));
        }

        EppNative custom = container.container();

        if (custom != null) {
            Call call = new Call("contains", c.at(), sourceLines, List.of(item));
            Boolean found = nativeAction(c.at(), () -> custom.contains(item, call));

            if (found != null) {
                return EppValue.bool(found);
            }
        }

        throw error("TypeError", c.at(), withArticle(container.typeName()) + " cannot contain things.", "Use 'contains' with a collection or text.");
    }

    private EppValue evalCompare(Expr.Compare c) {
        EppValue left = eval(c.left());
        EppValue right = eval(c.right());

        if (c.implicit() && right.isBoolean() && !left.isBoolean()) {
            return right;
        }

        boolean result;

        switch (c.op()) {
            case EQ: {
                result = left.equals(right);
                break;
            }

            case GT: {
                result = requireNumber(left, c.at(), "'greater than'") > requireNumber(right, c.at(), "'greater than'");
                break;
            }

            case GE: {
                result = requireNumber(left, c.at(), "'greater than or equal to'") >= requireNumber(right, c.at(), "'greater than or equal to'");
                break;
            }

            case LE: {
                result = requireNumber(left, c.at(), "'less than or equal to'") <= requireNumber(right, c.at(), "'less than or equal to'");
                break;
            }

            default: {
                result = requireNumber(left, c.at(), "'less than'") < requireNumber(right, c.at(), "'less than'");
                break;
            }
        }

        boolean answer;

        if (c.negated()) {
            answer = !result;
        } else {
            answer = result;
        }

        return EppValue.bool(answer);
    }

    private EppValue arithmetic(Token op, EppValue left, EppValue right) {
        // TODO pemdas? nah
        if (left.isNumber() && right.isNumber()) {
            return numberOperation(op, left.asNumber(), right.asNumber());
        }

        EppNative custom;

        if (left.container() != null) {
            custom = left.container();
        } else {
            custom = right.container();
        }

        if (custom != null) {
            Call call = new Call(op.value, op, sourceLines, List.of(left, right)).withMath((a, b) -> arithmetic(op, a, b));
            EppValue done = nativeAction(op, () -> custom.arithmetic(op.type.name().toLowerCase(java.util.Locale.ROOT), left, right, call));

            if (done != null) {
                return done;
            }

            throw error("TypeError", op, withArticle(custom.typeName()) + " cannot be used with '" + op.value + "'.", "Use its properties or methods instead.");
        }

        if (left.isObject() || right.isObject()) {
            throw error("TypeError", op, "Essays cannot be used with '" + op.value + "'.", "Call one of the essay's methods instead.");
        }

        if (op.type == TokenType.PLUS && (left.isString() || right.isString())) {
            return EppValue.string(left.toString() + right);
        }

        throw error("TypeError", op, "You cannot use '" + op.value + "' with a " + left.typeName() + " and a " + right.typeName() + ".", "Use numbers for arithmetic. Use 'plus' to join text.");
    }

    private long wholeNumber(EppValue value, Token at, String what) {
        if (!value.isNumber() || !EppType.INTEGER.accepts(value)) {
            throw error("TypeError", at, what + " needs whole numbers, but found '" + value + "'.", "Convert it with 'as integer'.");
        }

        return (long) value.asNumber();
    }

    private EppValue bits(Token op, double a, double b) {
        // bit math on doubles, casts to an int. TODO byte dtype?
        long left = wholeNumber(EppValue.number(a), op, "'" + op.value + "'");
        long right = wholeNumber(EppValue.number(b), op, "'" + op.value + "'");
        boolean shifting = op.type == TokenType.SHIFT_LEFT || op.type == TokenType.SHIFT_RIGHT;

        if (shifting && (right < 0 || right > 63)) {
            throw error("MathError", op, "A shift must be between 0 and 63 places.", "Use a smaller number.");
        }

        long result;

        switch (op.type) {
            case BIT_AND: {
                result = left & right;
                break;
            }

            case BIT_OR: {
                result = left | right;
                break;
            }

            case BIT_XOR: {
                result = left ^ right;
                break;
            }

            case SHIFT_LEFT: {
                result = left << right;
                break;
            }

            default: {
                result = left >> right;
                break;
            }
        }

        if (op.type == TokenType.SHIFT_LEFT && result >> right != left || !EppType.INTEGER.accepts(EppValue.number(result))) {
            throw error("MathError", op, "That result is too large to hold exactly.", "Use smaller numbers.");
        }

        return EppValue.number(result);
    }

    private EppValue numberOperation(Token op, double a, double b) {
        switch (op.type) {
            case BIT_AND:

            case BIT_OR:

            case BIT_XOR:

            case SHIFT_LEFT:

            case SHIFT_RIGHT: {
                return bits(op, a, b);
            }

            default: {
                break;
            }
        }

        double result;

        switch (op.type) {
            case PLUS: {
                result = a + b;
                break;
            }

            case MINUS: {
                result = a - b;
                break;
            }

            case TIMES: {
                result = a * b;
                break;
            }

            case OVER: {
                if (b == 0) {
                    throw error("MathError", op, "Division by zero is forbidden in polite company.", "Make sure the number after 'over' is not 0.");
                }

                result = a / b;
                break;
            }

            case POWER: {
                result = Math.pow(a, b);
                break;
            }

            case MODULO: {
                if (b == 0) {
                    throw error("MathError", op, "Modulo by zero makes no sense.", "Make sure the number after 'modulo' is not 0.");
                }

                result = a % b;
                break;
            }

            case ROOT: {
                if (b == 0) {
                    throw error("MathError", op, "Cannot take the 0th root of a number.", "Use a non-zero root like '4 root 2'.");
                }

                if (a < 0 && b % 2 == 0) {
                    throw error("MathError", op, "Even roots of negative numbers require imaginary math, which is against English++ rules.", "Use a positive number before 'root'.");
                }

                if (a < 0) {
                    result = -Math.pow(-a, 1.0 / b);
                } else {
                    result = Math.pow(a, 1.0 / b);
                }

                break;
            }

            default: {
                throw error("SyntaxError", op, "Unknown math operator '" + op.value + "'.", "Use plus, minus, times, over, power, modulo, or root.");
            }
        }

        return EppValue.number(result);
    }

    private double requireNumber(EppValue value, Token at, String what) {
        if (!value.isNumber()) {
            throw error("TypeError", at, what + " must be a number, but found a " + value.typeName() + ".", "Use a number here.");
        }

        return value.asNumber();
    }

    private int checkedIndex(EppValue indexValue, int size, Token at, boolean allowEnd) {
        double number = requireNumber(indexValue, at, "An index");

        if (!Double.isFinite(number) || number != Math.floor(number)) {
            throw error("ValueError", at, "Indexes must be whole numbers.", "Use an integer index, starting at 0.");
        }

        int maximum;

        if (allowEnd) {
            maximum = size;
        } else {
            maximum = size - 1;
        }

        if (number < 0 || number > maximum) {
            String hint3;

            if (size == 0 && !allowEnd) {
                hint3 = "This collection is empty.";
            } else {
                hint3 = "Choose an index from 0 through " + maximum + ".";
            }

            throw error("IndexError", at, "Index " + (long) number + " is out of range.", hint3);
        }

        return (int) number;
    }
}
