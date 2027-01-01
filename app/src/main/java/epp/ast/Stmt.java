package epp.ast;

import java.util.List;

import epp.lib.ExtStmt;
import epp.token.Token;

public sealed interface Stmt {
    // things that do stuff. getters everywhere, sorry not sorry ;)
    Token at();

    enum ListOpKind {
        ADD, REMOVE_VALUE, REMOVE_AT, INSERT, CLEAR, SET, SET_CELL
    }

    final class Block implements Stmt {
        private final Token at;
        private final List<Stmt> statements;
        private final boolean scoped;

        public Block(Token at, List<Stmt> statements, boolean scoped) {
            this.at = at;
            this.statements = statements;
            this.scoped = scoped;
        }

        public Token at() {
            return at;
        }

        public List<Stmt> statements() {
            return statements;
        }

        public boolean scoped() {
            return scoped;
        }
    }

    final class Print implements Stmt {
        private final Token at;
        private final Expr value;

        public Print(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }

    final class Write implements Stmt {
        private final Token at;
        private final Expr value;

        public Write(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }

    final class Wipe implements Stmt {
        private final Token at;
        private final Expr value;

        public Wipe(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }

    final class Debug implements Stmt {
        private final Token at;
        private final Expr value;

        public Debug(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }

    final class Declare implements Stmt {
        private final Token at;
        private final String name;
        private final boolean constant;
        private final Expr init;
        private final epp.value.EppValue.EppType type;

        public Declare(Token at, String name, boolean constant, Expr init, epp.value.EppValue.EppType type) {
            this.at = at;
            this.name = name;
            this.constant = constant;
            this.init = init;
            this.type = type;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }

        public boolean constant() {
            return constant;
        }

        public Expr init() {
            return init;
        }

        public epp.value.EppValue.EppType type() {
            return type;
        }
    }

    final class Assign implements Stmt {
        private final Token at;
        private final String name;
        private final Expr value;

        public Assign(Token at, String name, Expr value) {
            this.at = at;
            this.name = name;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }

        public Expr value() {
            return value;
        }
    }

    final class FieldAssign implements Stmt {
        private final Token at;
        private final Expr object;
        private final String field;
        private final Expr value;

        public FieldAssign(Token at, Expr object, String field, Expr value) {
            this.at = at;
            this.object = object;
            this.field = field;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr object() {
            return object;
        }

        public String field() {
            return field;
        }

        public Expr value() {
            return value;
        }
    }

    final class ListOp implements Stmt {
        private final Token at;
        private final Expr target;
        private final ListOpKind kind;
        private final Expr a;
        private final Expr b;
        private final Expr c;

        public ListOp(Token at, Expr target, ListOpKind kind, Expr a, Expr b, Expr c) {
            this.at = at;
            this.target = target;
            this.kind = kind;
            this.a = a;
            this.b = b;
            this.c = c;
        }

        public Token at() {
            return at;
        }

        public Expr target() {
            return target;
        }

        public ListOpKind kind() {
            return kind;
        }

        public Expr a() {
            return a;
        }

        public Expr b() {
            return b;
        }

        public Expr c() {
            return c;
        }
    }

    final class ExprStmt implements Stmt {
        private final Token at;
        private final Expr expr;

        public ExprStmt(Token at, Expr expr) {
            this.at = at;
            this.expr = expr;
        }

        public Token at() {
            return at;
        }

        public Expr expr() {
            return expr;
        }
    }

    final class Branch {
        private final Expr condition;
        private final Stmt body;

        public Branch(Expr condition, Stmt body) {
            this.condition = condition;
            this.body = body;
        }

        public Expr condition() {
            return condition;
        }

        public Stmt body() {
            return body;
        }
    }

    final class If implements Stmt {
        private final Token at;
        private final List<Branch> branches;
        private final Stmt otherwise;

        public If(Token at, List<Branch> branches, Stmt otherwise) {
            this.at = at;
            this.branches = branches;
            this.otherwise = otherwise;
        }

        public Token at() {
            return at;
        }

        public List<Branch> branches() {
            return branches;
        }

        public Stmt otherwise() {
            return otherwise;
        }
    }

    final class IndexSet implements Stmt {
        private final Token at;
        private final Expr target;
        private final List<Expr> indices;
        private final Expr value;

        public IndexSet(Token at, Expr target, List<Expr> indices, Expr value) {
            this.at = at;
            this.target = target;
            this.indices = indices;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr target() {
            return target;
        }

        public List<Expr> indices() {
            return indices;
        }

        public Expr value() {
            return value;
        }
    }

    final class Cite implements Stmt {
        private final Token at;
        private final epp.runtime.Guts.Module module;

        public Cite(Token at, epp.runtime.Guts.Module module) {
            this.at = at;
            this.module = module;
        }

        public Token at() {
            return at;
        }

        public epp.runtime.Guts.Module module() {
            return module;
        }
    }

    final class FunctionDef implements Stmt {
        private final Token at;
        private final epp.lib.Loading.FunctionRef function;

        public FunctionDef(Token at, epp.lib.Loading.FunctionRef function) {
            this.at = at;
            this.function = function;
        }

        public Token at() {
            return at;
        }

        public epp.lib.Loading.FunctionRef function() {
            return function;
        }
    }

    final class Share implements Stmt {
        private final Token at;
        private final List<String> names;

        public Share(Token at, List<String> names) {
            this.at = at;
            this.names = names;
        }

        public Token at() {
            return at;
        }

        public List<String> names() {
            return names;
        }
    }

    final class Ext implements Stmt {
        private final Token at;
        private final String name;
        private final ExtStmt node;

        public Ext(Token at, String name, ExtStmt node) {
            this.at = at;
            this.name = name;
            this.node = node;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }

        public ExtStmt node() {
            return node;
        }
    }

    final class Case {
        private final List<Expr> values;
        private final Stmt body;

        public Case(List<Expr> values, Stmt body) {
            this.values = values;
            this.body = body;
        }

        public List<Expr> values() {
            return values;
        }

        public Stmt body() {
            return body;
        }
    }

    final class Check implements Stmt {
        private final Token at;
        private final Expr subject;
        private final List<Case> cases;
        private final Stmt otherwise;

        public Check(Token at, Expr subject, List<Case> cases, Stmt otherwise) {
            this.at = at;
            this.subject = subject;
            this.cases = cases;
            this.otherwise = otherwise;
        }

        public Token at() {
            return at;
        }

        public Expr subject() {
            return subject;
        }

        public List<Case> cases() {
            return cases;
        }

        public Stmt otherwise() {
            return otherwise;
        }
    }

    final class While implements Stmt {
        private final Token at;
        private final Expr condition;
        private final Stmt body;

        public While(Token at, Expr condition, Stmt body) {
            this.at = at;
            this.condition = condition;
            this.body = body;
        }

        public Token at() {
            return at;
        }

        public Expr condition() {
            return condition;
        }

        public Stmt body() {
            return body;
        }
    }

    final class ForEach implements Stmt {
        private final Token at;
        private final String variable;
        private final Expr iterable;
        private final Stmt body;

        public ForEach(Token at, String variable, Expr iterable, Stmt body) {
            this.at = at;
            this.variable = variable;
            this.iterable = iterable;
            this.body = body;
        }

        public Token at() {
            return at;
        }

        public String variable() {
            return variable;
        }

        public Expr iterable() {
            return iterable;
        }

        public Stmt body() {
            return body;
        }
    }

    final class ForRange implements Stmt {
        private final Token at;
        private final String variable;
        private final Expr from;
        private final Expr to;
        private final Expr step;
        private final Stmt body;

        public ForRange(Token at, String variable, Expr from, Expr to, Expr step, Stmt body) {
            this.at = at;
            this.variable = variable;
            this.from = from;
            this.to = to;
            this.step = step;
            this.body = body;
        }

        public Token at() {
            return at;
        }

        public String variable() {
            return variable;
        }

        public Expr from() {
            return from;
        }

        public Expr to() {
            return to;
        }

        public Expr step() {
            return step;
        }

        public Stmt body() {
            return body;
        }
    }

    final class Leave implements Stmt {
        private final Token at;

        public Leave(Token at) {
            this.at = at;
        }

        public Token at() {
            return at;
        }
    }

    final class Skip implements Stmt {
        private final Token at;

        public Skip(Token at) {
            this.at = at;
        }

        public Token at() {
            return at;
        }
    }

    final class GiveBack implements Stmt {
        private final Token at;
        private final Expr value;

        public GiveBack(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }

    final class Try implements Stmt {
        private final Token at;
        private final Stmt body;
        private final Stmt catchBody;
        private final String catchVariable;
        private final Stmt elseBody;

        public Try(Token at, Stmt body, Stmt catchBody, String catchVariable, Stmt elseBody) {
            this.at = at;
            this.body = body;
            this.catchBody = catchBody;
            this.catchVariable = catchVariable;
            this.elseBody = elseBody;
        }

        public Token at() {
            return at;
        }

        public Stmt body() {
            return body;
        }

        public Stmt catchBody() {
            return catchBody;
        }

        public String catchVariable() {
            return catchVariable;
        }

        public Stmt elseBody() {
            return elseBody;
        }
    }

    final class MethodDef {
        private final Token at;
        private final String name;
        private final List<String> params;
        private final List<epp.value.EppValue.EppType> types;
        private final Stmt body;

        public MethodDef(Token at, String name, List<String> params, List<epp.value.EppValue.EppType> types, Stmt body) {
            this.at = at;
            this.name = name;
            this.params = params;
            this.types = types;
            this.body = body;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }

        public List<String> params() {
            return params;
        }

        public List<epp.value.EppValue.EppType> types() {
            return types;
        }

        public Stmt body() {
            return body;
        }
    }

    final class Mutate implements Stmt {
        private final Token at;
        private final Expr target;
        private final String verb;
        private final Token operator;
        private final Expr value;

        public Mutate(Token at, Expr target, String verb, Token operator, Expr value) {
            this.at = at;
            this.target = target;
            this.verb = verb;
            this.operator = operator;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr target() {
            return target;
        }

        public String verb() {
            return verb;
        }

        public Token operator() {
            return operator;
        }

        public Expr value() {
            return value;
        }
    }

    final class ClassDef implements Stmt {
        private final Token at;
        private final String name;
        private final Block header;
        private final List<MethodDef> methods;
        private final Block closing;

        public ClassDef(Token at, String name, Block header, List<MethodDef> methods, Block closing) {
            this.at = at;
            this.name = name;
            this.header = header;
            this.methods = methods;
            this.closing = closing;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }

        public Block header() {
            return header;
        }

        public List<MethodDef> methods() {
            return methods;
        }

        public Block closing() {
            return closing;
        }
    }

    final class Close implements Stmt {
        private final Token at;
        private final Expr target;

        public Close(Token at, Expr target) {
            this.at = at;
            this.target = target;
        }

        public Token at() {
            return at;
        }

        public Expr target() {
            return target;
        }
    }

    final class Wait implements Stmt {
        private final Token at;
        private final Expr value;

        public Wait(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }

    final class End implements Stmt {
        private final Token at;
        private final Expr value;

        public End(Token at, Expr value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }
    }
}
