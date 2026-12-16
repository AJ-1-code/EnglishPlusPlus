package epp.ast;

import java.util.List;

import epp.lib.ExtExpr;
import epp.lib.FunctionRef;
import epp.token.Token;
import epp.value.EppValue;

// Everything that produces a value.
public sealed interface Expr {

    // The token to point at when reporting an error about this expression. 
    Token at();

    enum CompareOp { EQ, GT, LT, GE, LE }

    record Literal(Token at, EppValue value) implements Expr {}

    record Variable(Token at, String name) implements Expr {}

    // The pronoun 'it' used as a value: the object whose method is running. 
    record SelfRef(Token at) implements Expr {}

    // at is the operator token (plus, minus, ...). 
    record Binary(Token at, Expr left, Expr right) implements Expr {}

    // A custom expression from a library's syntax.
    record Ext(Token at, String name, ExtExpr node) implements Expr {}

    // A call to a library function. The parser has already resolved which function it is.
    record Call(Token at, FunctionRef function, List<Expr> args) implements Expr {}

    record ListLiteral(Token at, List<Expr> items) implements Expr {}

    // rows by cols grid; either items (row-major) or fill, or neither (all zeros). 
    record GridLiteral(Token at, Expr rows, Expr cols, List<Expr> items, Expr fill) implements Expr {}

    // 2 by 3 by 3 array [of ...]: an array with any number of dimensions.
    record ArrayLiteral(Token at, List<Expr> dims, List<Expr> items, Expr fill) implements Expr {}

    // thing get at using 1, 0, 1: reads a position given by any number of indexes.
    record GetAt(Token at, Expr container, List<Expr> indices) implements Expr {}

    // item 2 of my list 
    record ItemOf(Token at, Expr index, Expr target) implements Expr {}

    // my list get 2   or   my grid get 1 by 0  (col is null for lists) 
    record Get(Token at, Expr target, Expr index, Expr col) implements Expr {}

    record LengthOf(Token at, Expr target) implements Expr {}

    record Contains(Token at, Expr container, Expr item) implements Expr {}

    record Field(Token at, Expr object, String name) implements Expr {}

    record MethodCall(Token at, Expr object, String method, List<Expr> args) implements Expr {}

    record NewObject(Token at, String className, List<Expr> args) implements Expr {}

    // kind is "line" or "number". prompt may be null. 
    record ReadInput(Token at, String kind, Expr prompt) implements Expr {}

    record TypeOf(Token at, Expr target) implements Expr {}

    // implicit: the subject was carried over from an earlier clause ("x is 1 or 2"). 
    record Compare(Token at, Expr left, CompareOp op, Expr right, boolean negated, boolean implicit) implements Expr {}

    record Logic(Token at, boolean isAnd, Expr left, Expr right) implements Expr {}

    record Not(Token at, Expr inner) implements Expr {}

    // value if condition else it equals other 
    record Conditional(Token at, Expr condition, Expr whenTrue, Expr whenFalse) implements Expr {}
}
