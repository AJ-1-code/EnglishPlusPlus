package epp.lib;

import epp.ast.Expr;
import epp.errors.EppError;
import epp.token.Token;
import epp.value.EppValue;

/** What custom syntax can do while it runs. */
public interface Context {

    /** Where the sentence is in the user's source. */
    Token at();

    /**
     * Evaluate an expression you got from {@link ParserApi}. The value is not copied: call
     * {@code copyForAssignment()} on anything you keep, so lists you store aren't shared with the program.
     */
    EppValue eval(Expr expression);

    /** Evaluate an expression that must be a custom value backed by {@code type}, and return the Java object. */
    <T> T nativeOf(Expr expression, Class<T> type);

    /** Build an error that points at this sentence. Throw the result. */
    EppError error(String type, String message, String suggestion);
}
