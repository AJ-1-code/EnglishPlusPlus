package epp.lib;

import epp.ast.Expr;
import epp.errors.EppError;
import epp.token.Token;
import epp.value.EppValue;

public interface Context {
    Token at();

    EppValue eval(Expr expression);

    <T> T nativeOf(Expr expression, Class<T> type);

    EppError error(String type, String message, String suggestion);
}
