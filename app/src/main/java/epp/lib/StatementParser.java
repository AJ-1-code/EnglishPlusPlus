package epp.lib;

/**
 * Reads a custom sentence that begins with a library keyword, such as {@code draw circle at 1 by 2.}
 * The keyword has been consumed. Read the rest, but not the final period: EPP does that.
 */
@FunctionalInterface
public interface StatementParser {
    ExtStmt parse(ParserApi p);
}
