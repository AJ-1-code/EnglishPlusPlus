package epp.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import epp.lib.Call;
import epp.lib.EppNative;
import epp.value.EppValue;

/**
 * An array with any number of dimensions: {@code 2 by 3 by 3 array}. It is a built-in value of the same kind
 * that library authors can write (an {@link EppNative}), so reading, looping, comparing and printing it
 * all go through the ordinary custom-value machinery.
 *
 * Like lists and grids, an array is copied when it is assigned or passed, so changing a copy never changes
 * the original.
 */
public final class NdArray implements EppNative {

    /** Arrays larger than this are refused, so a typing mistake can't use up all of memory. */
    public static final int MAX_CELLS = 10_000_000;

    private final int[] shape;
    private final EppValue[] data;

    public NdArray(int[] shape, EppValue fill) {
        this.shape = shape.clone();
        this.data = new EppValue[sizeOf(shape)];
        for (int i = 0; i < data.length; i++) data[i] = fill.copyForAssignment();
    }

    private NdArray(int[] shape, EppValue[] data) {
        this.shape = shape;
        this.data = data;
    }

    /** The number of cells in an array of this shape. */
    public static int sizeOf(int[] shape) {
        long total = 1;
        for (int dimension : shape) total *= dimension;
        return (int) total;
    }

    public int[] shape() { return shape.clone(); }

    public int rank() { return shape.length; }

    public int size() { return data.length; }

    public EppValue getFlat(int index) { return data[index]; }

    public void setFlat(int index, EppValue value) { data[index] = value; }

    // indexing

    private int flatIndex(int[] indices) {
        int flat = 0;
        for (int axis = 0; axis < shape.length; axis++) flat = flat * shape[axis] + indices[axis];
        return flat;
    }

    /** Reads the indices from a call, checking each against its dimension. */
    private int[] indicesFrom(Call call, int count) {
        int[] indices = new int[count];
        for (int i = 0; i < count; i++) indices[i] = call.index(i, shape[i]);
        return indices;
    }

    /** Checks how many positions were given. {@code verb} is "get" or "set", for the hint. */
    private void requireIndexCount(Call call, boolean mustBeFull, String verb) {
        int count = call.count();

        if (count == 0 || count > shape.length || (mustBeFull && count != shape.length)) {
            String dimensions = shape.length + " dimension" + (shape.length == 1 ? "" : "s");
            String example = exampleIndices(shape.length);

            throw call.error("IndexError",
                "This array has " + dimensions + " (" + shapeText() + "), so " + (mustBeFull ? "" : "up to ") + shape.length
                    + " position" + (shape.length == 1 ? " is" : "s are") + " " + (mustBeFull ? "needed" : "allowed")
                    + ", but you gave " + count + ".",
                verb.equals("set") ? "Write: set at using " + example.substring(0, example.length() - 1) + " to 5."
                                   : "Write: get at using " + example);
        }
    }

    /** The part of the array that starts with these leading indices, as an array of its own. */
    private NdArray slice(int[] leading) {
        int[] rest = Arrays.copyOfRange(shape, leading.length, shape.length);
        int block = sizeOf(rest);

        int offset = 0;
        for (int axis = 0; axis < leading.length; axis++) offset = offset * shape[axis] + leading[axis];
        offset *= block;

        EppValue[] copy = new EppValue[block];
        for (int i = 0; i < block; i++) copy[i] = data[offset + i].copyForAssignment();
        return new NdArray(rest, copy);
    }

    // text 

    private String shapeText() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < shape.length; i++) text.append(i > 0 ? " by " : "").append(shape[i]);
        return text.toString();
    }

    private static String exampleIndices(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) text.append(i > 0 ? ", " : "").append(0);
        return text + ".";
    }

    @Override
    public String typeName() {
        return "array";
    }

    @Override
    public String display() {
        StringBuilder text = new StringBuilder();
        render(text, 0, 0);
        return text.toString();
    }

    private int render(StringBuilder text, int axis, int offset) {
        text.append('[');
        for (int i = 0; i < shape[axis]; i++) {
            if (i > 0) text.append(", ");

            if (axis == shape.length - 1) {
                text.append(data[offset++]);
            } else {
                offset = render(text, axis + 1, offset);
            }
        }
        text.append(']');
        return offset;
    }

    // value behaviour

    @Override
    public EppNative copy() {
        EppValue[] copy = new EppValue[data.length];
        for (int i = 0; i < data.length; i++) copy[i] = data[i].copyForAssignment();
        return new NdArray(shape.clone(), copy);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof NdArray that && Arrays.equals(shape, that.shape) && Arrays.equals(data, that.data);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(shape) + Arrays.hashCode(data);
    }

    // property

    @Override
    public EppValue getProperty(String name, Call call) {
        return switch (name) {
            case "shape" -> {
                List<EppValue> dimensions = new ArrayList<>();
                for (int dimension : shape) dimensions.add(EppValue.number(dimension));
                yield EppValue.list(dimensions);
            }
            case "rank" -> EppValue.number(shape.length);
            case "size" -> EppValue.number(data.length);
            default -> null;
        };
    }

    // reading and writing cells

    /** "arr get at using 1, 0, 1". With fewer positions than dimensions, gives the sub-array that starts there. */
    @Override
    public EppValue item(Call call) {
        requireIndexCount(call, false, "get");
        int[] indices = indicesFrom(call, call.count());

        if (indices.length == shape.length) return data[flatIndex(indices)];
        return EppValue.nativeValue(slice(indices));
    }

    /** "arr set at using 1, 0, 1 to 9." */
    @Override
    public boolean setItem(EppValue value, Call call) {
        requireIndexCount(call, true, "set");
        data[flatIndex(indicesFrom(call, shape.length))] = value;
        return true;
    }

    @Override
    public EppValue length(Call call) {
        return EppValue.number(data.length);
    }

    @Override
    public Boolean contains(EppValue item, Call call) {
        for (EppValue value : data) {
            if (value.equals(item)) return true;
        }
        return false;
    }

    @Override
    public List<EppValue> items(Call call) {
        return new ArrayList<>(Arrays.asList(data));
    }

    // methods

    @Override
    public EppValue callMethod(String name, Call call) {
        switch (name) {
            case "fill" -> {
                requireCount(call, name, 1);
                for (int i = 0; i < data.length; i++) data[i] = call.arg(0).copyForAssignment();
                return EppValue.NOTHING;
            }

            case "flatten" -> {
                requireCount(call, name, 0);
                List<EppValue> all = new ArrayList<>();
                for (EppValue value : data) all.add(value.copyForAssignment());
                return EppValue.list(all);
            }

            case "reshape" -> {
                if (call.count() == 0) requireCount(call, name, shape.length);
                int[] newShape = new int[call.count()];
                for (int i = 0; i < newShape.length; i++) {
                    double dimension = call.number(i);
                    if (dimension < 1 || dimension != Math.floor(dimension)) {
                        throw call.error("ValueError", "An array size must be a whole number of at least 1.", "Write something like: reshape using 3, 2.");
                    }
                    newShape[i] = (int) dimension;
                }

                if (sizeOf(newShape) != data.length) {
                    throw call.error("ValueError",
                        "This array has " + data.length + " cells, so it can't be reshaped to " + Arrays.toString(newShape).replaceAll("[\\[\\]]", "") + ".",
                        "The new sizes must multiply to " + data.length + ".");
                }

                return EppValue.nativeValue(new NdArray(newShape, ((NdArray) copy()).data));
            }

            case "slice" -> {
                if (call.count() == 0 || call.count() >= shape.length) {
                    throw call.error("IndexError",
                        "'slice' needs between 1 and " + (shape.length - 1) + " positions for an array of " + shape.length + " dimension"
                            + (shape.length == 1 ? "" : "s") + ".",
                        shape.length == 1 ? "A one-dimensional array has no slices; use: get at using 0." : "Write: slice using 0.");
                }
                return EppValue.nativeValue(slice(indicesFrom(call, call.count())));
            }

            case "transpose" -> {
                requireCount(call, name, 0);
                return EppValue.nativeValue(transposed());
            }

            case "sum", "average", "minimum", "maximum" -> {
                requireCount(call, name, 0);
                return EppValue.number(statistic(name, call));
            }

            default -> {
                return null;
            }
        }
    }

    private static void requireCount(Call call, String method, int expected) {
        if (call.count() != expected) {
            throw call.error("ArityError",
                "'" + method + "' needs " + expected + " value" + (expected == 1 ? "" : "s") + ", but got " + call.count() + ".",
                expected == 0 ? "Call it without 'using'." : "Write: ... " + method + " using ...");
        }
    }

    /** The same cells with the order of the dimensions reversed (rows and columns swap, for two dimensions). */
    private NdArray transposed() {
        int rank = shape.length;
        int[] newShape = new int[rank];
        for (int axis = 0; axis < rank; axis++) newShape[axis] = shape[rank - 1 - axis];

        EppValue[] moved = new EppValue[data.length];
        int[] from = new int[rank];

        for (int flat = 0; flat < data.length; flat++) {
            int remainder = flat;
            for (int axis = rank - 1; axis >= 0; axis--) {
                from[axis] = remainder % shape[axis];
                remainder /= shape[axis];
            }

            int target = 0;
            for (int axis = 0; axis < rank; axis++) target = target * newShape[axis] + from[rank - 1 - axis];
            moved[target] = data[flat].copyForAssignment();
        }

        return new NdArray(newShape, moved);
    }

    private double statistic(String kind, Call call) {
        double sum = 0;
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;

        for (EppValue value : data) {
            if (!value.isNumber()) {
                throw call.error("TypeError", "'" + kind + "' needs an array of numbers, but it holds a " + value.typeName() + ".",
                    "Use numbers in the array.");
            }
            double number = value.asNumber();
            sum += number;
            low = Math.min(low, number);
            high = Math.max(high, number);
        }

        return switch (kind) {
            case "sum" -> sum;
            case "average" -> sum / data.length;
            case "minimum" -> low;
            default -> high;
        };
    }

    // math on whole arrays 

    /**
     * Math applies to every cell: {@code arr times 2}, {@code 10 minus arr}, or {@code arr plus other}
     * when both have the same shape.
     */
    @Override
    public EppValue arithmetic(String operation, EppValue left, EppValue right, Call call) {
        NdArray first = left.isNative() && left.asNative() instanceof NdArray a ? a : null;
        NdArray second = right.isNative() && right.asNative() instanceof NdArray b ? b : null;

        if (first != null && second != null) {
            if (!Arrays.equals(first.shape, second.shape)) {
                throw call.error("ValueError",
                    "These arrays have different shapes (" + first.shapeText() + " and " + second.shapeText() + "), so they can't be combined.",
                    "Math between two arrays needs the same shape.");
            }

            EppValue[] result = new EppValue[first.data.length];
            for (int i = 0; i < result.length; i++) result[i] = combine(operation, first.data[i], second.data[i], call);
            return EppValue.nativeValue(new NdArray(first.shape.clone(), result));
        }

        NdArray array = first != null ? first : second;
        EppValue other = first != null ? right : left;

        if (other.isNative() || other.isList() || other.isGrid() || other.isObject()) return null;

        EppValue[] result = new EppValue[array.data.length];
        for (int i = 0; i < result.length; i++) {
            result[i] = first != null ? combine(operation, array.data[i], other, call) : combine(operation, other, array.data[i], call);
        }
        return EppValue.nativeValue(new NdArray(array.shape.clone(), result));
    }

    private static EppValue combine(String operation, EppValue a, EppValue b, Call call) {
        if (operation.equals("plus") && (a.isString() || b.isString())) {
            return EppValue.string(a.toString() + b.toString());
        }

        if (!a.isNumber() || !b.isNumber()) {
            EppValue bad = a.isNumber() ? b : a;
            throw call.error("TypeError", "Math on an array needs numbers, but found a " + bad.typeName() + ".",
                "Use numbers in the array.");
        }

        double x = a.asNumber();
        double y = b.asNumber();

        return EppValue.number(switch (operation) {
            case "plus" -> x + y;
            case "minus" -> x - y;
            case "times" -> x * y;
            case "over" -> {
                if (y == 0) throw call.error("MathError", "Division by zero is forbidden in polite company.", "Make sure the number after 'over' is not 0.");
                yield x / y;
            }
            case "modulo" -> {
                if (y == 0) throw call.error("MathError", "Division by zero is forbidden in polite company.", "Make sure the number after 'modulo' is not 0.");
                yield x % y;
            }
            case "power" -> Math.pow(x, y);
            case "root" -> Math.pow(x, 1.0 / y);
            default -> throw call.error("TypeError", "An array can't be used with '" + operation + "'.", "Use plus, minus, times, over, power, modulo, or root.");
        });
    }
}
