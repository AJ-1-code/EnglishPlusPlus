package epp.lib;

/**
 * Reads a custom expression. The word that triggered it (like "dictionary") has already been consumed;
 * read whatever follows and return what should happen when the expression is evaluated.
 */
@FunctionalInterface
public interface OperandParser {
    ExtExpr parse(ParserApi p);
}
