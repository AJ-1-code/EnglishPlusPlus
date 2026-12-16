package epp.lib;

import java.util.List;

import epp.ast.Expr;
import epp.errors.EppError;
import epp.token.Token;

/**
 * What a library's syntax code can do while it is reading a sentence. It is deliberately small:
 * look at the next word, consume expected words, and read expressions. {@link Expr} values are
 * opaque handles you hand back to {@link Context#eval} when the sentence runs.
 */
public interface ParserApi {

    /** The next token, without consuming it. */
    Token peek();

    /** Is the next token this word? Works for plain words, EPP keywords (like "with") and library keywords. */
    boolean atWord(String word);

    /** Consume the next token if it is this word. */
    boolean acceptWord(String word);

    /** Consume this word, or fail with a clear syntax error. */
    Token expectWord(String word);

    /** Consume a list separator: ",", ", and", or "and". Returns false if the list has ended. */
    boolean acceptSeparator();

    /** Is the next token the period that ends the sentence? */
    boolean atSentenceEnd();

    /** A full expression, such as "1 plus 2". Reads left to right. */
    Expr expression();

    /** A single operand: a value, name, function call or parenthesised group. */
    Expr operand();

    /** One or more expressions joined by commas and/or "and". */
    List<Expr> items();

    /** An error pointing at the next token. Throw the result. */
    EppError error(String type, String message, String suggestion);
}
