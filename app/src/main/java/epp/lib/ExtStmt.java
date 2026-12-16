package epp.lib;

/** A custom sentence that is ready to run. */
@FunctionalInterface
public interface ExtStmt {
    void run(Context ctx);
}
