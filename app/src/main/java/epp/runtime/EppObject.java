package epp.runtime;

// An instance. Its fields live in its own environment. Objects are shared, not copied.
public final class EppObject {

    private final EppClass eppClass;
    private final Environment fields;
    private boolean closed = false;

    public EppObject(EppClass eppClass) {
        this.eppClass = eppClass;
        this.fields = new Environment(eppClass.definedIn());
    }

    public EppClass getEppClass() { return eppClass; }

    public Environment getFields() { return fields; }

    public boolean isClosed() { return closed; }

    public void markClosed() { closed = true; }
}
