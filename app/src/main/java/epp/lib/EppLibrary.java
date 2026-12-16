package epp.lib;

/**
 * Base class for every Java library. Extend it, give the library an id, and describe
 * what it offers inside {@link #register}. Nothing else is required.
 *
 * Users load a library with "cite <id>."
 */
public abstract class EppLibrary {

    /** The name used in "cite <id>.": lowercase letters and digits, starting with a letter. */
    public abstract String id();

    /** Describe the library's functions and constants. Called once per run. */
    protected abstract void register(Library lib);

    /** Called by the loader; library authors do not call this. */
    final void describe(Library lib) {
        register(lib);
    }
}
