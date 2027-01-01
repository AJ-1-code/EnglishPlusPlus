package epp.lib;

import java.util.List;

import epp.ast.Expr;
import epp.errors.EppError;
import epp.token.Token;

public interface ParserApi {
    Token peek();

    boolean atWord(String word);

    boolean acceptWord(String word);

    Token expectWord(String word);

    boolean acceptSeparator();

    boolean atSentenceEnd();

    Expr expression();

    Expr operand();

    List<Expr> items();

    EppError error(String type, String message, String suggestion);
}
