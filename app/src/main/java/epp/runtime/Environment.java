package epp.runtime;

import java.util.HashMap;
import java.util.HashSet;

import epp.value.EppValue;

/** One scope. Lookups walk outward through parent scopes. */
public final class Environment {

    private final Environment parent;
    private final HashMap<String, EppValue> variables = new HashMap<>();
    private final HashSet<String> constants = new HashSet<>();

    public Environment(Environment parent) {
        this.parent = parent;
    }

    public boolean declaredHere(String name) {
        return variables.containsKey(name);
    }

    public void define(String name, EppValue value, boolean constant) {
        variables.put(name, value);
        if (constant) {
            constants.add(name);
        } else {
            constants.remove(name);
        }
    }

    // The scope that owns this name, or null if it was never introduced.
    public Environment owner(String name) {
        for (Environment e = this; e != null; e = e.parent) {
            if (e.variables.containsKey(name)) return e;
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
        return constants.contains(name);
    }
}
