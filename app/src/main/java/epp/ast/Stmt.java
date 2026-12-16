package epp.ast;

import java.util.List;

import epp.lib.ExtStmt;
import epp.token.Token;

/** Everything that does something. */
public sealed interface Stmt {

    Token at();

    enum ListOpKind { ADD, REMOVE_VALUE, REMOVE_AT, INSERT, CLEAR, SET, SET_CELL }

    record Block(Token at, List<Stmt> statements, boolean scoped) implements Stmt {}

    record Print(Token at, Expr value) implements Stmt {}

    record Write(Token at, Expr value) implements Stmt {}

    record Wipe(Token at, Expr value) implements Stmt{}

    record Debug(Token at, Expr value) implements Stmt {}

    record Declare(Token at, String name, boolean constant, Expr init) implements Stmt {}

    record Assign(Token at, String name, Expr value) implements Stmt {}

    record FieldAssign(Token at, Expr object, String field, Expr value) implements Stmt {}

    // a, b and c depend on kind; unused ones are null.
    record ListOp(Token at, Expr target, ListOpKind kind, Expr a, Expr b, Expr c) implements Stmt {}

    record ExprStmt(Token at, Expr expr) implements Stmt {}

    record Branch(Expr condition, Stmt body) {}

    record If(Token at, List<Branch> branches, Stmt otherwise) implements Stmt {}

    // thing set at using 1, 0, 1 to value.
    record IndexSet(Token at, Expr target, List<Expr> indices, Expr value) implements Stmt {}

    // cite <library>. for an EPP library: load it (once), then bring in what it shares.
    record Cite(Token at, epp.runtime.Module module) implements Stmt {}

    // A top-level "to name use inputs do ... stop." Registered while parsing; nothing happens when it runs.
    record FunctionDef(Token at, epp.lib.FunctionRef function) implements Stmt {}

    // share a, b, and c. Names what a library offers to the programs that cite it.
    record Share(Token at, List<String> names) implements Stmt {}

    // A custom sentence from a library's syntax.
    record Ext(Token at, String name, ExtStmt node) implements Stmt {}

    // check <subject> do when <values> then ... otherwise ... stop.
    record Case(List<Expr> values, Stmt body) {}

    record Check(Token at, Expr subject, List<Case> cases, Stmt otherwise) implements Stmt {}

    record While(Token at, Expr condition, Stmt body) implements Stmt {}

    record ForEach(Token at, String variable, Expr iterable, Stmt body) implements Stmt {}

    record ForRange(Token at, String variable, Expr from, Expr to, Expr step, Stmt body) implements Stmt {}

    record Leave(Token at) implements Stmt {}

    record Skip(Token at) implements Stmt {}

    record GiveBack(Token at, Expr value) implements Stmt {}

    record Try(Token at, Stmt body, Stmt catchBody, String catchVariable, Stmt elseBody) implements Stmt {}

    record MethodDef(Token at, String name, List<String> params, Stmt body) {}

    record ClassDef(Token at, String name, Block header, List<MethodDef> methods, Block closing) implements Stmt {}

    record Close(Token at, Expr target) implements Stmt {}

    record Wait(Token at, Expr value) implements Stmt {}

    record End(Token at, Expr value) implements Stmt {}
}
