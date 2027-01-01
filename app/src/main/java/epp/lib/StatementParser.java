package epp.lib;

@FunctionalInterface
public interface StatementParser {
    ExtStmt parse(ParserApi p);
}
