package epp.lib;

import epp.ast.Expr;

@FunctionalInterface
public interface VerbParser {
    ExtStmt parse(Expr target, ParserApi p);
}
