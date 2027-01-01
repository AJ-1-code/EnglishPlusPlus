package epp.ast;

import java.util.List;

import epp.lib.ExtExpr;
import epp.lib.Loading.FunctionRef;
import epp.token.Token;
import epp.value.EppValue;

public sealed interface Expr {
    // things that turn into values
    Token at();

    enum CompareOp {
        EQ, GT, LT, GE, LE
    }

    final class Literal implements Expr {
        private final Token at;
        private final EppValue value;

        public Literal(Token at, EppValue value) {
            this.at = at;
            this.value = value;
        }

        public Token at() {
            return at;
        }

        public EppValue value() {
            return value;
        }
    }

    final class Variable implements Expr {
        private final Token at;
        private final String name;

        public Variable(Token at, String name) {
            this.at = at;
            this.name = name;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }
    }

    final class SelfRef implements Expr {
        private final Token at;

        public SelfRef(Token at) {
            this.at = at;
        }

        public Token at() {
            return at;
        }
    }

    final class Binary implements Expr {
        private final Token at;
        private final Expr left;
        private final Expr right;

        public Binary(Token at, Expr left, Expr right) {
            this.at = at;
            this.left = left;
            this.right = right;
        }

        public Token at() {
            return at;
        }

        public Expr left() {
            return left;
        }

        public Expr right() {
            return right;
        }
    }

    final class Ext implements Expr {
        private final Token at;
        private final String name;
        private final ExtExpr node;

        public Ext(Token at, String name, ExtExpr node) {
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

        public ExtExpr node() {
            return node;
        }
    }

    final class Call implements Expr {
        private final Token at;
        private final FunctionRef function;
        private final List<Expr> args;

        public Call(Token at, FunctionRef function, List<Expr> args) {
            this.at = at;
            this.function = function;
            this.args = args;
        }

        public Token at() {
            return at;
        }

        public FunctionRef function() {
            return function;
        }

        public List<Expr> args() {
            return args;
        }
    }

    final class GetAt implements Expr {
        private final Token at;
        private final Expr container;
        private final List<Expr> indices;

        public GetAt(Token at, Expr container, List<Expr> indices) {
            this.at = at;
            this.container = container;
            this.indices = indices;
        }

        public Token at() {
            return at;
        }

        public Expr container() {
            return container;
        }

        public List<Expr> indices() {
            return indices;
        }
    }

    final class ItemOf implements Expr {
        private final Token at;
        private final Expr index;
        private final Expr target;

        public ItemOf(Token at, Expr index, Expr target) {
            this.at = at;
            this.index = index;
            this.target = target;
        }

        public Token at() {
            return at;
        }

        public Expr index() {
            return index;
        }

        public Expr target() {
            return target;
        }
    }

    final class Get implements Expr {
        private final Token at;
        private final Expr target;
        private final Expr index;
        private final Expr col;

        public Get(Token at, Expr target, Expr index, Expr col) {
            this.at = at;
            this.target = target;
            this.index = index;
            this.col = col;
        }

        public Token at() {
            return at;
        }

        public Expr target() {
            return target;
        }

        public Expr index() {
            return index;
        }

        public Expr col() {
            return col;
        }
    }

    final class LengthOf implements Expr {
        private final Token at;
        private final Expr target;

        public LengthOf(Token at, Expr target) {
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

    final class Contains implements Expr {
        private final Token at;
        private final Expr container;
        private final Expr item;

        public Contains(Token at, Expr container, Expr item) {
            this.at = at;
            this.container = container;
            this.item = item;
        }

        public Token at() {
            return at;
        }

        public Expr container() {
            return container;
        }

        public Expr item() {
            return item;
        }
    }

    final class Field implements Expr {
        private final Token at;
        private final Expr object;
        private final String name;

        public Field(Token at, Expr object, String name) {
            this.at = at;
            this.object = object;
            this.name = name;
        }

        public Token at() {
            return at;
        }

        public Expr object() {
            return object;
        }

        public String name() {
            return name;
        }
    }

    final class MethodCall implements Expr {
        private final Token at;
        private final Expr object;
        private final String method;
        private final List<Expr> args;

        public MethodCall(Token at, Expr object, String method, List<Expr> args) {
            this.at = at;
            this.object = object;
            this.method = method;
            this.args = args;
        }

        public Token at() {
            return at;
        }

        public Expr object() {
            return object;
        }

        public String method() {
            return method;
        }

        public List<Expr> args() {
            return args;
        }
    }

    final class NewObject implements Expr {
        private final Token at;
        private final String className;
        private final List<Expr> args;
        private final List<String> names;

        public NewObject(Token at, String className, List<Expr> args, List<String> names) {
            this.at = at;
            this.className = className;
            this.args = args;
            this.names = names;
        }

        public Token at() {
            return at;
        }

        public String className() {
            return className;
        }

        public List<Expr> args() {
            return args;
        }

        public List<String> names() {
            return names;
        }
    }

    final class Collection implements Expr {
        private final Token at;
        private final String word;
        private final epp.lib.CollectionFactory factory;
        private final List<Expr> items;

        public Collection(Token at, String word, epp.lib.CollectionFactory factory, List<Expr> items) {
            this.at = at;
            this.word = word;
            this.factory = factory;
            this.items = items;
        }

        public Token at() {
            return at;
        }

        public String word() {
            return word;
        }

        public epp.lib.CollectionFactory factory() {
            return factory;
        }

        public List<Expr> items() {
            return items;
        }
    }

    final class Shaped implements Expr {
        private final Token at;
        private final String word;
        private final epp.lib.ShapeFactory factory;
        private final List<Expr> dimensions;
        private final List<Expr> items;
        private final Expr fill;

        public Shaped(Token at, String word, epp.lib.ShapeFactory factory, List<Expr> dimensions, List<Expr> items, Expr fill) {
            this.at = at;
            this.word = word;
            this.factory = factory;
            this.dimensions = dimensions;
            this.items = items;
            this.fill = fill;
        }

        public Token at() {
            return at;
        }

        public String word() {
            return word;
        }

        public epp.lib.ShapeFactory factory() {
            return factory;
        }

        public List<Expr> dimensions() {
            return dimensions;
        }

        public List<Expr> items() {
            return items;
        }

        public Expr fill() {
            return fill;
        }
    }

    final class Cast implements Expr {
        private final Token at;
        private final Expr value;
        private final epp.value.EppValue.EppType type;

        public Cast(Token at, Expr value, epp.value.EppValue.EppType type) {
            this.at = at;
            this.value = value;
            this.type = type;
        }

        public Token at() {
            return at;
        }

        public Expr value() {
            return value;
        }

        public epp.value.EppValue.EppType type() {
            return type;
        }
    }

    final class BitNot implements Expr {
        private final Token at;
        private final Expr value;

        public BitNot(Token at, Expr value) {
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

    final class TypeOf implements Expr {
        private final Token at;
        private final Expr target;

        public TypeOf(Token at, Expr target) {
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

    final class Compare implements Expr {
        private final Token at;
        private final Expr left;
        private final CompareOp op;
        private final Expr right;
        private final boolean negated;
        private final boolean implicit;

        public Compare(Token at, Expr left, CompareOp op, Expr right, boolean negated, boolean implicit) {
            this.at = at;
            this.left = left;
            this.op = op;
            this.right = right;
            this.negated = negated;
            this.implicit = implicit;
        }

        public Token at() {
            return at;
        }

        public Expr left() {
            return left;
        }

        public CompareOp op() {
            return op;
        }

        public Expr right() {
            return right;
        }

        public boolean negated() {
            return negated;
        }

        public boolean implicit() {
            return implicit;
        }
    }

    final class Logic implements Expr {
        private final Token at;
        private final boolean isAnd;
        private final Expr left;
        private final Expr right;

        public Logic(Token at, boolean isAnd, Expr left, Expr right) {
            this.at = at;
            this.isAnd = isAnd;
            this.left = left;
            this.right = right;
        }

        public Token at() {
            return at;
        }

        public boolean isAnd() {
            return isAnd;
        }

        public Expr left() {
            return left;
        }

        public Expr right() {
            return right;
        }
    }

    final class Not implements Expr {
        private final Token at;
        private final Expr inner;

        public Not(Token at, Expr inner) {
            this.at = at;
            this.inner = inner;
        }

        public Token at() {
            return at;
        }

        public Expr inner() {
            return inner;
        }
    }

    final class Conditional implements Expr {
        private final Token at;
        private final Expr condition;
        private final Expr whenTrue;
        private final Expr whenFalse;

        public Conditional(Token at, Expr condition, Expr whenTrue, Expr whenFalse) {
            this.at = at;
            this.condition = condition;
            this.whenTrue = whenTrue;
            this.whenFalse = whenFalse;
        }

        public Token at() {
            return at;
        }

        public Expr condition() {
            return condition;
        }

        public Expr whenTrue() {
            return whenTrue;
        }

        public Expr whenFalse() {
            return whenFalse;
        }
    }
}
