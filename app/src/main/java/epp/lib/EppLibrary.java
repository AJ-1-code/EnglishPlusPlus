package epp.lib;

public abstract class EppLibrary {
    public abstract String id();

    protected abstract void register(Library lib);

    final void describe(Library lib) {
        register(lib);
    }
}
