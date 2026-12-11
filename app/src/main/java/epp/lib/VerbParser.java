package epp.lib;

import epp.ast.Expr;

/**
 * Reads a custom sentence of the form "target verb ...", such as {@code my dict define 4 as "x".}
 * The target and the verb have been consumed. Read the rest, but not the final period: EPP does that.
 */
@FunctionalInterface
public interface VerbParser {
    ExtStmt parse(Expr target, ParserApi p);
}
