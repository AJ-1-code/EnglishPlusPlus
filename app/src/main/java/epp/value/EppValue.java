package epp.value;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import epp.lib.EppNative;
import epp.runtime.EppObject;

public final class EppValue {

    public enum Type {
        NUMBER, STRING, BOOLEAN, LIST, GRID, OBJECT, NATIVE, NOTHING
    }

    public static final EppValue NOTHING = new EppValue(Type.NOTHING, 0, null);

    private final Type type;
    private final double numberValue;
    private final Object ref;

    private EppValue(Type type, double number, Object ref) {
        this.type = type;
        this.numberValue = number;
        this.ref = ref;
    }

    public static EppValue number(double value) {
        return new EppValue(Type.NUMBER, value, null);
    }

    public static EppValue string(String value) {
        return new EppValue(Type.STRING, 0, Objects.requireNonNull(value));
    }

    public static EppValue bool(boolean value) {
        return new EppValue(Type.BOOLEAN, value ? 1 : 0, null);
    }

    public static EppValue list(List<EppValue> values) {
        return new EppValue(Type.LIST, 0, new ArrayList<>(Objects.requireNonNull(values)));
    }

    public static EppValue grid(EppGrid grid) {
        return new EppValue(Type.GRID, 0, Objects.requireNonNull(grid));
    }

    public static EppValue object(EppObject object) {
        return new EppValue(Type.OBJECT, 0, Objects.requireNonNull(object));
    }

    // A value implemented in Java by a library.
    public static EppValue nativeValue(EppNative value) {
        return new EppValue(Type.NATIVE, 0, Objects.requireNonNull(value));
    }

    public Type getType() { return type; }

    public boolean isNumber() { return type == Type.NUMBER; }
    public boolean isString() { return type == Type.STRING; }
    public boolean isBoolean() { return type == Type.BOOLEAN; }
    public boolean isList() { return type == Type.LIST; }
    public boolean isGrid() { return type == Type.GRID; }
    public boolean isObject() { return type == Type.OBJECT; }
    public boolean isNative() { return type == Type.NATIVE; }
    public boolean isNothing() { return type == Type.NOTHING; }

    // Numbers, text, booleans and nothing: values that are not collections or objects.
    public boolean isScalar() {
        return type == Type.NUMBER || type == Type.STRING || type == Type.BOOLEAN || type == Type.NOTHING;
    }

    public double asNumber() {
        requireType(Type.NUMBER);
        return numberValue;
    }

    public String asString() {
        requireType(Type.STRING);
        return (String) ref;
    }

    public boolean asBoolean() {
        requireType(Type.BOOLEAN);
        return numberValue != 0;
    }

    @SuppressWarnings("unchecked")
    public List<EppValue> asList() {
        requireType(Type.LIST);
        return (List<EppValue>) ref;
    }

    public EppGrid asGrid() {
        requireType(Type.GRID);
        return (EppGrid) ref;
    }

    public EppObject asObject() {
        requireType(Type.OBJECT);
        return (EppObject) ref;
    }

    public EppNative asNative() {
        requireType(Type.NATIVE);
        return (EppNative) ref;
    }

    // Lists and grids have value semantics (copied on assignment); objects are shared. Custom values choose.
    public EppValue copyForAssignment() {
        return switch (type) {
            case LIST -> {
                ArrayList<EppValue> copy = new ArrayList<>();
                for (EppValue item : asList()) {
                    copy.add(item.copyForAssignment());
                }
                yield new EppValue(Type.LIST, 0, copy);
            }
            case GRID -> new EppValue(Type.GRID, 0, asGrid().copy());
            case NATIVE -> {
                EppNative original = asNative();
                EppNative copy = original.copy();
                yield copy == original ? this : nativeValue(copy);
            }
            default -> this;
        };
    }

    // Returns the name of the type of this value.
    public String typeName() {
        return switch (type) {
            case NUMBER -> "number";
            case STRING -> "string";
            case BOOLEAN -> "boolean";
            case LIST -> "list";
            case GRID -> "grid";
            case NOTHING -> "nothing";
            case OBJECT -> "essay about " + asObject().getEppClass().name();
            case NATIVE -> asNative().typeName();
        };
    }

    private void requireType(Type expected) {
        if (type != expected) {
            throw new IllegalStateException("Expected " + expected + ", found " + type);
        }
    }

    private static String formatNumber(double value) {
        if (Double.isFinite(value)
                && value == Math.rint(value)
                && value >= Long.MIN_VALUE
                && value <= Long.MAX_VALUE) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }

    @Override
    public String toString() {
        return switch (type) {
            case NUMBER -> formatNumber(numberValue);
            case STRING -> (String) ref;
            case BOOLEAN -> Boolean.toString(numberValue != 0);
            case LIST -> ref.toString();
            case GRID -> ref.toString();
            case NOTHING -> "nothing";
            case OBJECT -> "<" + typeName() + ">";
            case NATIVE -> asNative().display();
        };
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof EppValue other)) return false;
        if (type != other.type) return false;

        return switch (type) {
            case NUMBER, BOOLEAN -> numberValue == other.numberValue;
            case NOTHING -> true;
            case OBJECT -> ref == other.ref;
            default -> ref.equals(other.ref);
        };
    }

    @Override
    public int hashCode() {
        return switch (type) {
            case NUMBER -> Double.hashCode(numberValue == 0 ? 0 : numberValue);
            case BOOLEAN -> Double.hashCode(numberValue);
            case NOTHING -> 0;
            case OBJECT -> System.identityHashCode(ref);
            default -> Objects.hash(type, ref);
        };
    }
}
