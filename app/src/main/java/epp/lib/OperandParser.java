package epp.lib;

@FunctionalInterface
public interface OperandParser {
    ExtExpr parse(ParserApi p);
}
