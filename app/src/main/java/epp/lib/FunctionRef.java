package epp.lib;

import epp.ast.Stmt;
import epp.runtime.Module;
import epp.value.EppValue;

/**
 * A callable function. The parser stores one of these in each call, so the interpreter needs no name
 * lookup. It is either written in Java (a library function) or in EPP (a "to ... do ... stop." definition).
 */
public final class FunctionRef {

    private final String name;
    private final int arity;
    private final NativeFunction body;

    // Only for functions written in EPP:
    private Stmt.MethodDef definition;
    private Module module;

    FunctionRef(String name, int arity, NativeFunction body) {
        this.name = name;
        this.arity = arity;
        this.body = body;
    }

    /** A function written in EPP. Its definition and module are filled in as the file is parsed. */
    public static FunctionRef forEpp(String name, int arity) {
        return new FunctionRef(name, arity, null);
    }

    public boolean isEpp() { return body == null; }

    public Stmt.MethodDef definition() { return definition; }

    public void setDefinition(Stmt.MethodDef definition) { this.definition = definition; }

    public Module module() { return module; }

    public void setModule(Module module) { this.module = module; }

    public String name() { return name; }

    public int arity() { return arity; }

    public EppValue invoke(Call call) {
        if (body == null) throw new IllegalStateException("'" + name + "' is written in EPP");
        return body.apply(call);
    }
}
