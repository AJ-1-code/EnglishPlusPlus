package epp.lib;

import java.util.List;

import epp.errors.EppError;
import epp.token.Token;
import epp.value.EppValue;

public final class Call {
    private final String functionName;
    private final Token at;
    private final String[] sourceLines;
    private final List<EppValue> args;

    public Call(String functionName, Token at, String[] sourceLines, List<EppValue> args) {
        this.functionName = functionName;
        this.at = at;
        this.sourceLines = sourceLines;
        this.args = args;
    }

    private java.util.function.BinaryOperator<EppValue> math;

    public Call withMath(java.util.function.BinaryOperator<EppValue> math) {
        this.math = math;
        return this;
    }

    public EppValue math(EppValue left, EppValue right) {
        return math.apply(left, right);
    }

    public int count() {
        return args.size();
    }

    public EppValue arg(int index) {
        return args.get(index);
    }

    public double number(int index) {
        EppValue value = args.get(index);

        if (!value.isNumber()) {
            throw wrongType(value, "a number");
        }

        return value.asNumber();
    }

    public int index(int argument, int size) {
        // System.out.println("checking an index");
        double value = number(argument);

        if (!Double.isFinite(value) || value != Math.floor(value)) {
            throw error("ValueError", "Indexes must be whole numbers.", "Use an integer index, starting at 0.");
        }

        if (value < 0 || value > size - 1) {
            String hint;

            if (size == 0) {
                hint = "This collection is empty.";
            } else {
                hint = "Choose an index from 0 through " + (size - 1) + ".";
            }

            throw error("IndexError", "Index " + (long) value + " is out of range.", hint);
        }

        return (int) value;
    }

    public String string(int index) {
        EppValue value = args.get(index);

        if (!value.isString()) {
            throw wrongType(value, "text");
        }

        return value.asString();
    }

    public boolean bool(int index) {
        EppValue value = args.get(index);

        if (!value.isBoolean()) {
            throw wrongType(value, "true or false");
        }

        return value.asBoolean();
    }

    public List<EppValue> list(int index) {
        EppValue value = args.get(index);

        if (!value.isList()) {
            throw wrongType(value, "a list");
        }

        return value.asList();
    }

    public <T> T nativeOf(int index, Class<T> type) {
        EppValue value = args.get(index);

        if (value.isNative() && type.isInstance(value.asNative().handle())) {
            return type.cast(value.asNative().handle());
        }

        throw wrongType(value, "a " + type.getSimpleName().toLowerCase(java.util.Locale.ROOT));
    }

    public EppError error(String type, String message, String suggestion) {
        return new EppError(type, at, sourceLines, message, suggestion);
    }

    private EppError wrongType(EppValue value, String expected) {
        return error("TypeError", "You cannot use '" + functionName + "' with a " + value.typeName() + ".", "Use " + expected + " with '" + functionName + "'.");
    }
}
