package epp.lib;

import java.util.List;

import epp.errors.EppError;
import epp.token.Token;
import epp.value.EppValue;

/**
 * One call of a library function: its arguments, plus helpers that report mistakes
 * at the right place in the user's source.
 */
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

    public int count() { return args.size(); }

    public EppValue arg(int index) { return args.get(index); }

    public double number(int index) {
        EppValue value = args.get(index);
        if (!value.isNumber()) throw wrongType(value, "a number");
        return value.asNumber();
    }

    /**
     * An argument used as a position in a collection of {@code size} items: a whole number from 0 up to
     * size - 1. Anything else is reported exactly like EPP reports a bad list index.
     */
    public int index(int argument, int size) {
        double value = number(argument);

        if (!Double.isFinite(value) || value != Math.floor(value)) {
            throw error("ValueError", "Indexes must be whole numbers.", "Use an integer index, starting at 0.");
        }

        if (value < 0 || value > size - 1) {
            throw error("IndexError", "Index " + (long) value + " is out of range.",
                size == 0 ? "This collection is empty." : "Choose an index from 0 through " + (size - 1) + ".");
        }

        return (int) value;
    }

    public String string(int index) {
        EppValue value = args.get(index);
        if (!value.isString()) throw wrongType(value, "text");
        return value.asString();
    }

    public boolean bool(int index) {
        EppValue value = args.get(index);
        if (!value.isBoolean()) throw wrongType(value, "true or false");
        return value.asBoolean();
    }

    public List<EppValue> list(int index) {
        EppValue value = args.get(index);
        if (!value.isList()) throw wrongType(value, "a list");
        return value.asList();
    }

    /**
     * The Java object behind a custom value argument. Works for values made with {@link TypeBuilder}
     * (returns the wrapped object) and for classes that implement {@link EppNative} themselves.
     */
    public <T> T nativeOf(int index, Class<T> type) {
        EppValue value = args.get(index);

        if (value.isNative() && type.isInstance(value.asNative().handle())) {
            return type.cast(value.asNative().handle());
        }

        throw wrongType(value, "a " + type.getSimpleName().toLowerCase(java.util.Locale.ROOT));
    }

    /** Build an error that points at the call in the user's source. */
    public EppError error(String type, String message, String suggestion) {
        return new EppError(type, at, sourceLines, message, suggestion);
    }

    private EppError wrongType(EppValue value, String expected) {
        return error("TypeError",
            "You cannot use '" + functionName + "' with a " + value.typeName() + ".",
            "Use " + expected + " with '" + functionName + "'.");
    }
}
