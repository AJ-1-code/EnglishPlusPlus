package epp.value;

import epp.builtin.StandardLibs.GridValue;
import epp.builtin.StandardLibs.ListValue;
import epp.lib.EppNative;
import epp.runtime.Guts.EppObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class EppValue {
    public enum Type {
        NUMBER, STRING, BOOLEAN, LIST, GRID, OBJECT, NATIVE, NOTHING
    }

    public static final EppValue NOTHING = new EppValue(Type.NOTHING, 0, null);
    private static final EppValue[] SMALL = new EppValue[1152];
    private final Type type;
    private final double numberValue;
    private final Object ref;

    private EppValue(Type type, double number, Object ref) {
        this.type = type;
        this.numberValue = number;
        this.ref = ref;
    }

    public static EppValue number(double value) {
        // reuse the small numbers so loops dont make a million copies of 1
        int small = (int) value;

        if (small == value && small >= -128 && small < 1024 && (small != 0 || Double.doubleToRawLongBits(value) == 0)) {
            EppValue cached = SMALL[small + 128];

            if (cached == null) {
                SMALL[small + 128] = cached = new EppValue(Type.NUMBER, small, null);
            }

            return cached;
        }

        return new EppValue(Type.NUMBER, value, null);
    }

    public static EppValue string(String value) {
        return new EppValue(Type.STRING, 0, Objects.requireNonNull(value));
    }

    public static EppValue bool(boolean value) {
        int asNumber2;

        if (value) {
            asNumber2 = 1;
        } else {
            asNumber2 = 0;
        }

        return new EppValue(Type.BOOLEAN, asNumber2, null);
    }

    public static EppValue list(List<EppValue> values) {
        // System.out.println("list of " + values.size());
        return new EppValue(Type.LIST, 0, new epp.builtin.StandardLibs.ListValue(Objects.requireNonNull(values)));
    }

    public static EppValue grid(EppGrid grid) {
        return new EppValue(Type.GRID, 0, new epp.builtin.StandardLibs.GridValue(Objects.requireNonNull(grid)));
    }

    public static EppValue object(EppObject object) {
        return new EppValue(Type.OBJECT, 0, Objects.requireNonNull(object));
    }

    public static EppValue nativeValue(EppNative value) {
        return new EppValue(Type.NATIVE, 0, Objects.requireNonNull(value));
    }

    public Type getType() {
        return type;
    }

    public boolean isNumber() {
        return type == Type.NUMBER;
    }

    public boolean isString() {
        return type == Type.STRING;
    }

    public boolean isBoolean() {
        return type == Type.BOOLEAN;
    }

    public boolean isList() {
        return type == Type.LIST;
    }

    public boolean isGrid() {
        return type == Type.GRID;
    }

    public boolean isObject() {
        return type == Type.OBJECT;
    }

    public boolean isNative() {
        return type == Type.NATIVE;
    }

    public boolean isNothing() {
        return type == Type.NOTHING;
    }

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

    public List<EppValue> asList() {
        requireType(Type.LIST);
        return ((epp.builtin.StandardLibs.ListValue) ref).items();
    }

    public EppGrid asGrid() {
        requireType(Type.GRID);
        return ((epp.builtin.StandardLibs.GridValue) ref).grid();
    }

    public EppNative container() {
        if (type == Type.LIST || type == Type.GRID || type == Type.NATIVE) {
            return (EppNative) ref;
        } else {
            return null;
        }
    }

    public EppObject asObject() {
        requireType(Type.OBJECT);
        return (EppObject) ref;
    }

    public EppNative asNative() {
        requireType(Type.NATIVE);
        return (EppNative) ref;
    }

    public EppValue copyForAssignment() {
        if (type != Type.LIST && type != Type.GRID && type != Type.NATIVE) {
            return this;
        }

        EppNative original = (EppNative) ref;
        EppNative copy = original.copy();

        if (copy == original) {
            return this;
        } else {
            return new EppValue(type, 0, copy);
        }
    }

    public String typeName() {
        switch (type) {
            case NUMBER: {
                return "number";
            }

            case STRING: {
                return "string";
            }

            case BOOLEAN: {
                return "boolean";
            }

            case LIST: {
                return "list";
            }

            case GRID: {
                return "grid";
            }

            case NOTHING: {
                return "nothing";
            }

            case OBJECT: {
                return "essay about " + asObject().getEppClass().name();
            }

            case NATIVE: {
                return asNative().typeName();
            }

            default: {
                throw new IllegalStateException("how did we even get here");
            }
        }
    }

    private void requireType(Type expected) {
        if (type != expected) {
            throw new IllegalStateException("Expected " + expected + ", found " + type);
        }
    }

    private static String formatNumber(double value) {
        if (Double.isFinite(value) && value == Math.rint(value) && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
            return Long.toString((long) value);
        }

        return Double.toString(value);
    }

    @Override
    public String toString() {
        switch (type) {
            case NUMBER: {
                return formatNumber(numberValue);
            }

            case STRING: {
                return (String) ref;
            }

            case BOOLEAN: {
                return Boolean.toString(numberValue != 0);
            }

            case LIST:

            case GRID: {
                return ((EppNative) ref).display();
            }

            case NOTHING: {
                return "nothing";
            }

            case OBJECT: {
                return "<" + typeName() + ">";
            }

            case NATIVE: {
                return asNative().display();
            }

            default: {
                throw new IllegalStateException("how did we even get here");
            }
        }
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof EppValue other)) {
            return false;
        }

        if (type != other.type) {
            return false;
        }

        switch (type) {
            case NUMBER:

            case BOOLEAN: {
                return numberValue == other.numberValue;
            }

            case NOTHING: {
                return true;
            }

            case OBJECT: {
                return ref == other.ref;
            }

            default: {
                return ref.equals(other.ref);
            }
        }
    }

    @Override
    public int hashCode() {
        switch (type) {
            case NUMBER: {
                double n;

                if (numberValue == 0) {
                    n = 0;
                } else {
                    n = numberValue;
                }

                return Double.hashCode(n);
            }

            case BOOLEAN: {
                return Double.hashCode(numberValue);
            }

            case NOTHING: {
                return 0;
            }

            case OBJECT: {
                return System.identityHashCode(ref);
            }

            default: {
                return Objects.hash(type, ref);
            }
        }
    }

    public enum EppType {
        // the types. finally
        INTEGER, DECIMAL, STRING, BOOLEAN, CHARACTER, NOTHING;

        private static final double LARGEST_EXACT = 9007199254740992.0;

        public String word() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static EppType of(String word) {
            for (EppType type : values()) {
                if (type.word().equals(word)) {
                    return type;
                }
            }

            return null;
        }

        public boolean accepts(EppValue value) {
            switch (this) {
                case INTEGER: {
                    return value.isNumber() && isWhole(value.asNumber());
                }

                case DECIMAL: {
                    return value.isNumber();
                }

                case STRING: {
                    return value.isString();
                }

                case BOOLEAN: {
                    return value.isBoolean();
                }

                case CHARACTER: {
                    return value.isString() && value.asString().length() == 1;
                }

                case NOTHING: {
                    return value.isNothing();
                }

                default: {
                    throw new IllegalStateException("how did we even get here");
                }
            }
        }

        private static boolean isWhole(double number) {
            return number == Math.rint(number) && Math.abs(number) <= LARGEST_EXACT;
        }

        public EppValue defaultValue() {
            switch (this) {
                case INTEGER:

                case DECIMAL: {
                    return EppValue.number(0);
                }

                case STRING: {
                    return EppValue.string("");
                }

                case BOOLEAN: {
                    return EppValue.bool(false);
                }

                case CHARACTER: {
                    return EppValue.string(" ");
                }

                case NOTHING: {
                    return EppValue.NOTHING;
                }

                default: {
                    throw new IllegalStateException("how did we even get here");
                }
            }
        }

        public EppValue convert(EppValue value) {
            if (accepts(value)) {
                return value;
            }

            switch (this) {
                case INTEGER: {
                    Double number = toNumber(value);

                    if (number == null || Double.isNaN(number) || Math.abs(number) > LARGEST_EXACT) {
                        return null;
                    }

                    return EppValue.number((double) number.longValue());
                }

                case DECIMAL: {
                    Double number = toNumber(value);

                    if (number == null) {
                        return null;
                    } else {
                        return EppValue.number(number);
                    }
                }

                case STRING: {
                    if (value.isScalar()) {
                        return EppValue.string(value.toString());
                    } else {
                        return null;
                    }
                }

                case BOOLEAN: {
                    String text;

                    if (value.isString() || value.isNumber()) {
                        text = value.toString().trim().toLowerCase(java.util.Locale.ROOT);
                    } else {
                        text = "";
                    }

                    if (text.equals("true") || (value.isNumber() && text.equals("1"))) {
                        return EppValue.bool(true);
                    }

                    if (text.equals("false") || (value.isNumber() && text.equals("0"))) {
                        return EppValue.bool(false);
                    }

                    return null;
                }

                case CHARACTER:

                case NOTHING: {
                    return null;
                }

                default: {
                    throw new IllegalStateException("how did we even get here");
                }
            }
        }

        private static Double toNumber(EppValue value) {
            if (value.isNumber()) {
                return value.asNumber();
            }

            if (value.isBoolean()) {
                if (value.asBoolean()) {
                    return 1.0;
                } else {
                    return 0.0;
                }
            }

            if (value.isString() && value.asString().trim().matches("-?\\d+(\\.\\d+)?")) {
                return Double.parseDouble(value.asString().trim());
            }

            return null;
        }
    }
}
