package epp.builtin;

import epp.lib.Call;
import epp.lib.Context;
import epp.lib.EppLibrary;
import epp.lib.EppNative;
import epp.lib.ExtExpr;
import epp.lib.Library;
import epp.lib.ParserApi;
import epp.value.EppGrid;
import epp.value.EppValue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static epp.value.EppValue.number;

public class StandardLibs {
    // math, lists, grids, arrays, input. the whole gang
    public static class MathLib extends EppLibrary {
        @Override
        public String id() {
            return "math";
        }

        @Override
        protected void register(Library lib) {
            lib.constant("pi", number(Math.PI));
            lib.constant("e", number(Math.E));
            lib.function("sin", 1, c -> number(Math.sin(c.number(0))));
            lib.function("cos", 1, c -> number(Math.cos(c.number(0))));
            lib.function("tan", 1, c -> number(Math.tan(c.number(0))));
            lib.function("round", 1, c -> number(Math.round(c.number(0))));
            lib.function("floor", 1, c -> number(Math.floor(c.number(0))));
            lib.function("ceil", 1, c -> number(Math.ceil(c.number(0))));
            lib.function("sqrt", 1, c -> number(Math.sqrt(c.number(0))));
            lib.function("abs", 1, c -> number(Math.abs(c.number(0))));
            lib.function("min", 2, c -> number(Math.min(c.number(0), c.number(1))));
            lib.function("max", 2, c -> number(Math.max(c.number(0), c.number(1))));
            lib.function("random", 0, c -> number(Math.random()));
        }
    }

    public static class ListsLib extends EppLibrary {
        @Override
        public String id() {
            return "lists";
        }

        @Override
        protected void register(Library lib) {
            lib.collection("list", (call, items) -> EppValue.list(items));
        }
    }

    public static class GridsLib extends EppLibrary {
        private static final int LARGEST_SIDE = 10_000;

        @Override
        public String id() {
            return "grids";
        }

        @Override
        protected void register(Library lib) {
            lib.shape("grid", GridsLib::create);
        }

        private static EppValue create(Call call, List<EppValue> dims, List<EppValue> items, EppValue fill) {
            if (dims.size() != 2) {
                throw call.error("ValueError", "A grid has rows and columns.", "Write: 2 by 3 grid.");
            }

            int[] size = new int[2];

            for (int i = 0; i < 2; i++) {
                EppValue side = dims.get(i);

                if (!side.isNumber() || side.asNumber() < 1 || side.asNumber() != Math.floor(side.asNumber()) || side.asNumber() > LARGEST_SIDE) {
                    throw call.error("ValueError", "A grid size must be a whole number of at least 1.", "Write something like: 2 by 3 grid.");
                }

                size[i] = (int) side.asNumber();
            }

            EppValue filling;

            if (fill == null) {
                filling = EppValue.number(0);
            } else {
                filling = fill;
            }

            EppGrid grid = new EppGrid(size[0], size[1], filling);

            if (items != null) {
                if (items.size() != grid.size()) {
                    throw call.error("ValueError", "A " + size[0] + " by " + size[1] + " grid needs " + grid.size() + " values, but you gave " + items.size() + ".", "List the values row by row, or use '" + size[0] + " by " + size[1] + " grid of 0s.'");
                }

                for (int i = 0; i < items.size(); i++) {
                    grid.setFlat(i, items.get(i).copyForAssignment());
                }
            }

            return EppValue.grid(grid);
        }
    }

    public static class ArraysLib extends EppLibrary {
        @Override
        public String id() {
            return "arrays";
        }

        @Override
        protected void register(Library lib) {
            lib.shape("array", ArraysLib::create);
        }

        private static EppValue create(Call call, List<EppValue> dims, List<EppValue> items, EppValue fill) {
            int[] shape = new int[dims.size()];
            long total = 1;

            for (int d = 0; d < shape.length; d++) {
                EppValue side = dims.get(d);

                if (!side.isNumber() || side.asNumber() < 1 || side.asNumber() != Math.floor(side.asNumber()) || side.asNumber() > NdArray.MAX_CELLS) {
                    throw call.error("ValueError", "An array size must be a whole number of at least 1.", "Write something like: 2 by 3 by 3 array.");
                }

                shape[d] = (int) side.asNumber();
                total *= shape[d];

                if (total > NdArray.MAX_CELLS) {
                    throw call.error("ValueError", "That array would have more than " + NdArray.MAX_CELLS + " cells, which is too many.", "Use smaller sizes.");
                }
            }

            EppValue filling;

            if (fill == null) {
                filling = EppValue.number(0);
            } else {
                filling = fill;
            }

            NdArray array = new NdArray(shape, filling);

            if (items != null) {
                if (items.size() != total) {
                    throw call.error("ValueError", "An array of that shape needs " + total + " values, but you gave " + items.size() + ".", "List the values in order, or use 'of 0s' to fill every cell.");
                }

                for (int i = 0; i < items.size(); i++) {
                    array.setFlat(i, items.get(i).copyForAssignment());
                }
            }

            return EppValue.nativeValue(array);
        }
    }

    public static class InputLib extends EppLibrary {
        // TODO make sure input(keyboard) doesnt get confused for input(terminal)
        private static BufferedReader stdin;

        @Override
        public String id() {
            return "input";
        }

        @Override
        protected void register(Library lib) {
            lib.operand("read", InputLib::parse);
        }

        private static ExtExpr parse(ParserApi p) {
            boolean number;

            if (p.acceptWord("line")) {
                number = false;
            } else if (p.acceptWord("number")) {
                number = true;
            } else {
                throw p.error("SyntaxError", "Expected 'line' or 'number' after 'read'.", "Write: a name equals read line.  or  an age equals read number.");
            }

            epp.ast.Expr prompt;

            if (p.acceptWord("with")) {
                prompt = p.operand();
            } else {
                prompt = null;
            }

            return ctx -> {
                EppValue promptValue = null;

                if (prompt != null) {
                    promptValue = ctx.eval(prompt);
                }

                return read(ctx, number, promptValue);
            };
        }

        private static EppValue read(Context ctx, boolean number, EppValue prompt) {
            // System.out.println("waiting on the user...");
            if (prompt != null) {
                System.out.print(prompt);
            }

            System.out.flush();
            String line;

            try {
                if (stdin == null) {
                    stdin = new BufferedReader(new InputStreamReader(System.in));
                }

                line = stdin.readLine();
            } catch (IOException e) {
                line = null;
            }

            if (line == null) {
                throw ctx.error("InputError", "There is no more input to read.", "Provide input when running, or check how many times you ask for it.");
            }

            if (!number) {
                return EppValue.string(line);
            }

            try {
                return EppValue.number(Double.parseDouble(line.trim()));
            } catch (NumberFormatException e) {
                throw ctx.error("ValueError", "'" + line + "' is not a number.", "Type digits like 42 or 3.5.");
            }
        }
    }

    public static final class ListValue implements EppNative {
        // its just an array list in a trenchcoat, dont judge me TODO switch for jarray to add primitive storage, and heterogenous storage without object cating.
        private final ArrayList<EppValue> items;

        public ListValue(List<EppValue> values) {
            items = new ArrayList<>(values);
        }

        public List<EppValue> items() {
            return items;
        }

        @Override
        public String typeName() {
            return "list";
        }

        @Override
        public String display() {
            return items.toString();
        }

        @Override
        public int positions() {
            return 1;
        }

        @Override
        public EppNative copy() {
            ArrayList<EppValue> copy = new ArrayList<>(items.size());

            for (EppValue item : items) {
                copy.add(item.copyForAssignment());
            }

            return new ListValue(copy);
        }

        @Override
        public EppValue length(Call call) {
            return EppValue.number(items.size());
        }

        @Override
        public Boolean contains(EppValue item, Call call) {
            return items.contains(item);
        }

        @Override
        public List<EppValue> items(Call call) {
            return new ArrayList<>(items);
        }

        @Override
        public EppValue item(Call call) {
            if (call.count() != 1) {
                return null;
            }

            return items.get(call.index(0, items.size()));
        }

        @Override
        public boolean setItem(EppValue value, Call call) {
            if (call.count() != 1) {
                return false;
            }

            items.set(call.index(0, items.size()), value);

            return true;
        }

        @Override
        public boolean change(String verb, Call call) {
            switch (verb) {
                case "add": {
                    items.add(call.arg(0).copyForAssignment());
                    break;
                }

                case "remove": {
                    if (!items.remove(call.arg(0))) {
                        throw call.error("ValueError", "The list does not contain '" + call.arg(0) + "'.", "Only remove values that are present, or use 'remove item <index>'.");
                    }

                    break;
                }

                case "remove item": {
                    items.remove(call.index(0, items.size()));
                    break;
                }

                case "insert": {
                    items.add(call.index(1, items.size() + 1), call.arg(0).copyForAssignment());
                    break;
                }

                case "clear": {
                    items.clear();
                    break;
                }

                case "set": {
                    items.set(call.index(0, items.size()), call.arg(1).copyForAssignment());
                    break;
                }

                default: {
                    return false;
                }
            }

            return true;
        }

        @Override
        public EppValue callMethod(String name, Call call) {
            return Stats.of(name, items, call);
        }

        @Override
        public EppValue arithmetic(String operation, EppValue left, EppValue right, Call call) {
            // list plus number = every number plus number. magic...
            if (left.isGrid() || right.isGrid()) {
                throw call.error("TypeError", "You cannot combine a list and a grid.", "Use two lists, two grids, or one of them with a single value.");
            }

            if ((left.isNative() || right.isNative())) {
                return null;
            }

            List<EppValue> result = new ArrayList<>();

            if (left.isList() && right.isList()) {
                List<EppValue> a = left.asList();
                List<EppValue> b = right.asList();

                if (a.size() != b.size()) {
                    throw call.error("ValueError", "Lists must be the same length to do math (" + a.size() + " and " + b.size() + ").", "Use lists of equal length, or a single value on one side.");
                }

                for (int i = 0; i < a.size(); i++) {
                    result.add(call.math(a.get(i), b.get(i)));
                }
            } else if (left.isList()) {
                for (EppValue item : left.asList()) {
                    result.add(call.math(item, right));
                }
            } else {
                for (EppValue item : right.asList()) {
                    result.add(call.math(left, item));
                }
            }

            return EppValue.list(result);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof ListValue that && items.equals(that.items);
        }

        @Override
        public int hashCode() {
            return items.hashCode();
        }
    }

    public static final class GridValue implements EppNative {
        private final EppGrid grid;

        public GridValue(EppGrid grid) {
            this.grid = grid;
        }

        public EppGrid grid() {
            return grid;
        }

        @Override
        public String typeName() {
            return "grid";
        }

        @Override
        public String display() {
            return grid.toString();
        }

        @Override
        public int positions() {
            return 2;
        }

        @Override
        public EppNative copy() {
            return new GridValue(grid.copy());
        }

        @Override
        public EppValue length(Call call) {
            return EppValue.number(grid.size());
        }

        private List<EppValue> cells() {
            List<EppValue> cells = new ArrayList<>(grid.size());

            for (int i = 0; i < grid.size(); i++) {
                cells.add(grid.getFlat(i));
            }

            return cells;
        }

        @Override
        public List<EppValue> items(Call call) {
            return cells();
        }

        @Override
        public Boolean contains(EppValue item, Call call) {
            return cells().contains(item);
        }

        @Override
        public EppValue callMethod(String name, Call call) {
            return Stats.of(name, cells(), call);
        }

        @Override
        public EppValue item(Call call) {
            if (call.count() != 2) {
                throw call.error("SyntaxError", "A grid needs a row and a column.", "Write: my grid get 0 by 1.");
            }

            return grid.get(call.index(0, grid.rows), call.index(1, grid.cols));
        }

        @Override
        public boolean setItem(EppValue value, Call call) {
            if (call.count() != 2) {
                return false;
            }

            grid.set(call.index(0, grid.rows), call.index(1, grid.cols), value);

            return true;
        }

        @Override
        public boolean change(String verb, Call call) {
            switch (verb) {
                case "clear": {
                    for (int i = 0; i < grid.size(); i++) {
                        grid.setFlat(i, EppValue.number(0));
                    }

                    break;
                }

                case "set cell": {
                    grid.set(call.index(0, grid.rows), call.index(1, grid.cols), call.arg(2).copyForAssignment());
                    break;
                }

                default: {
                    return false;
                }
            }

            return true;
        }

        @Override
        public EppValue arithmetic(String operation, EppValue left, EppValue right, Call call) {
            if (left.isList() || right.isList()) {
                throw call.error("TypeError", "You cannot combine a list and a grid.", "Use two lists, two grids, or one of them with a single value.");
            }

            if (left.isNative() || right.isNative()) {
                return null;
            }

            EppGrid shape;

            if (left.isGrid()) {
                shape = left.asGrid();
            } else {
                shape = right.asGrid();
            }

            if (left.isGrid() && right.isGrid() && (left.asGrid().rows != right.asGrid().rows || left.asGrid().cols != right.asGrid().cols)) {
                throw call.error("ValueError", "Grids must be the same size to do math.", "Use grids with the same number of rows and columns.");
            }

            EppGrid result = new EppGrid(shape.rows, shape.cols, EppValue.number(0));

            for (int i = 0; i < shape.size(); i++) {
                EppValue a;

                if (left.isGrid()) {
                    a = left.asGrid().getFlat(i);
                } else {
                    a = left;
                }

                EppValue b;

                if (right.isGrid()) {
                    b = right.asGrid().getFlat(i);
                } else {
                    b = right;
                }

                result.setFlat(i, call.math(a, b));
            }

            return EppValue.grid(result);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof GridValue that && grid.equals(that.grid);
        }

        @Override
        public int hashCode() {
            return grid.hashCode();
        }
    }

    public static final class NdArray implements EppNative {
        public static final int MAX_CELLS = 10_000_000;
        private final int[] shape;
        private final EppValue[] data;

        public NdArray(int[] shape, EppValue fill) {
            this.shape = shape.clone();
            this.data = new EppValue[sizeOf(shape)];

            for (int i = 0; i < data.length; i++) {
                data[i] = fill.copyForAssignment();
            }
        }

        //TODO switch to use numj? built in simd/pp/multithreaded/gpu acceled/my own methods. 
        private NdArray(int[] shape, EppValue[] data) {
            this.shape = shape;
            this.data = data;
        }

        public static int sizeOf(int[] shape) {
            long total = 1;

            for (int dimension : shape) {
                total *= dimension;
            }

            return (int) total;
        }

        public int[] shape() {
            return shape.clone();
        }

        public int rank() {
            return shape.length;
        }

        public int size() {
            return data.length;
        }

        public EppValue getFlat(int index) {
            return data[index];
        }

        public void setFlat(int index, EppValue value) {
            data[index] = value;
        }

        private int flatIndex(int[] indices) {
            int flat = 0;

            for (int axis = 0; axis < shape.length; axis++) {
                flat = flat * shape[axis] + indices[axis];
            }

            return flat;
        }

        private int[] indicesFrom(Call call, int count) {
            int[] indices = new int[count];

            for (int i = 0; i < count; i++) {
                indices[i] = call.index(i, shape[i]);
            }

            return indices;
        }

        private void requireIndexCount(Call call, boolean mustBeFull, String verb) {
            int count = call.count();

            if (count == 0 || count > shape.length || (mustBeFull && count != shape.length)) {
                String plural;

                if (shape.length == 1) {
                    plural = "";
                } else {
                    plural = "s";
                }

                String dimensions = shape.length + " dimension" + plural;
                String example = exampleIndices(shape.length);
                String upTo;

                if (mustBeFull) {
                    upTo = "";
                } else {
                    upTo = "up to ";
                }

                String positionWord;

                if (shape.length == 1) {
                    positionWord = " is";
                } else {
                    positionWord = "s are";
                }

                String neededWord;

                if (mustBeFull) {
                    neededWord = "needed";
                } else {
                    neededWord = "allowed";
                }

                String hint2;

                if (verb.equals("set")) {
                    hint2 = "Write: set at using " + example.substring(0, example.length() - 1) + " to 5.";
                } else {
                    hint2 = "Write: get at using " + example;
                }

                throw call.error("IndexError", "This array has " + dimensions + " (" + shapeText() + "), so " + upTo + shape.length + " position" + positionWord + " " + neededWord + ", but you gave " + count + ".", hint2);
            }
        }

        private NdArray slice(int[] leading) {
            int[] rest = Arrays.copyOfRange(shape, leading.length, shape.length);
            int block = sizeOf(rest);
            int offset = 0;

            for (int axis = 0; axis < leading.length; axis++) {
                offset = offset * shape[axis] + leading[axis];
            }

            offset *= block;
            EppValue[] copy = new EppValue[block];

            for (int i = 0; i < block; i++) {
                copy[i] = data[offset + i].copyForAssignment();
            }

            return new NdArray(rest, copy);
        }

        private String shapeText() {
            StringBuilder text = new StringBuilder();

            for (int i = 0; i < shape.length; i++) {
                String separator;

                if (i > 0) {
                    separator = " by ";
                } else {
                    separator = "";
                }

                text.append(separator).append(shape[i]);
            }

            return text.toString();
        }

        private static String exampleIndices(int count) {
            StringBuilder text = new StringBuilder();

            for (int i = 0; i < count; i++) {
                String comma;

                if (i > 0) {
                    comma = ", ";
                } else {
                    comma = "";
                }

                text.append(comma).append(0);
            }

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
                if (i > 0) {
                    text.append(", ");
                }

                if (axis == shape.length - 1) {
                    text.append(data[offset++]);
                } else {
                    offset = render(text, axis + 1, offset);
                }
            }

            text.append(']');

            return offset;
        }

        @Override
        public EppNative copy() {
            EppValue[] copy = new EppValue[data.length];

            for (int i = 0; i < data.length; i++) {
                copy[i] = data[i].copyForAssignment();
            }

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

        @Override
        public EppValue callMethod(String name, Call call) {
            EppValue statistic = Stats.of(name, Arrays.asList(data), call);

            if (statistic != null) {
                return statistic;
            }

            return arrayMethod(name, call);
        }

        @Override
        public EppValue getProperty(String name, Call call) {
            switch (name) {
                case "shape": {
                    List<EppValue> dimensions = new ArrayList<>();

                    for (int dimension : shape) {
                        dimensions.add(EppValue.number(dimension));
                    }

                    return EppValue.list(dimensions);
                }

                case "rank": {
                    return EppValue.number(shape.length);
                }

                case "size": {
                    return EppValue.number(data.length);
                }

                default: {
                    return null;
                }
            }
        }

        @Override
        public EppValue item(Call call) {
            requireIndexCount(call, false, "get");
            int[] indices = indicesFrom(call, call.count());

            if (indices.length == shape.length) {
                return data[flatIndex(indices)];
            }

            return EppValue.nativeValue(slice(indices));
        }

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
                if (value.equals(item)) {
                    return true;
                }
            }

            return false;
        }

        @Override
        public List<EppValue> items(Call call) {
            return new ArrayList<>(Arrays.asList(data));
        }

        private EppValue arrayMethod(String name, Call call) {
            switch (name) {
                case "fill": {
                    requireCount(call, name, 1);

                    for (int i = 0; i < data.length; i++) {
                        data[i] = call.arg(0).copyForAssignment();
                    }

                    return EppValue.NOTHING;
                }

                case "flatten": {
                    requireCount(call, name, 0);
                    List<EppValue> all = new ArrayList<>();

                    for (EppValue value : data) {
                        all.add(value.copyForAssignment());
                    }

                    return EppValue.list(all);
                }

                case "reshape": {
                    if (call.count() == 0) {
                        requireCount(call, name, shape.length);
                    }

                    int[] newShape = new int[call.count()];

                    for (int i = 0; i < newShape.length; i++) {
                        double dimension = call.number(i);

                        if (dimension < 1 || dimension != Math.floor(dimension)) {
                            throw call.error("ValueError", "An array size must be a whole number of at least 1.", "Write something like: reshape using 3, 2.");
                        }

                        newShape[i] = (int) dimension;
                    }

                    if (sizeOf(newShape) != data.length) {
                        throw call.error("ValueError", "This array has " + data.length + " cells, so it can't be reshaped to " + Arrays.toString(newShape).replaceAll("[\\[\\]]", "") + ".", "The new sizes must multiply to " + data.length + ".");
                    }

                    return EppValue.nativeValue(new NdArray(newShape, ((NdArray) copy()).data));
                }

                case "slice": {
                    if (call.count() == 0 || call.count() >= shape.length) {
                        String ending;

                        if (shape.length == 1) {
                            ending = "";
                        } else {
                            ending = "s";
                        }

                        String sliceHint;

                        if (shape.length == 1) {
                            sliceHint = "A one-dimensional array has no slices; use: get at using 0.";
                        } else {
                            sliceHint = "Write: slice using 0.";
                        }

                        throw call.error("IndexError", "'slice' needs between 1 and " + (shape.length - 1) + " positions for an array of " + shape.length + " dimension" + ending + ".", sliceHint);
                    }

                    return EppValue.nativeValue(slice(indicesFrom(call, call.count())));
                }

                case "transpose": {
                    requireCount(call, name, 0);
                    return EppValue.nativeValue(transposed());
                }

                case "sum":

                case "average":

                case "minimum":

                case "maximum": {
                    requireCount(call, name, 0);
                    return EppValue.number(statistic(name, call));
                }

                default: {
                    return null;
                }
            }
        }

        private static void requireCount(Call call, String method, int expected) {
            if (call.count() != expected) {
                String s2;

                if (expected == 1) {
                    s2 = "";
                } else {
                    s2 = "s";
                }

                String help;

                if (expected == 0) {
                    help = "Call it without 'using'.";
                } else {
                    help = "Write: ... " + method + " using ...";
                }

                throw call.error("ArityError", "'" + method + "' needs " + expected + " value" + s2 + ", but got " + call.count() + ".", help);
            }
        }

        private NdArray transposed() {
            int rank = shape.length;
            int[] newShape = new int[rank];

            for (int axis = 0; axis < rank; axis++) {
                newShape[axis] = shape[rank - 1 - axis];
            }

            EppValue[] moved = new EppValue[data.length];
            int[] from = new int[rank];

            for (int flat = 0; flat < data.length; flat++) {
                int remainder = flat;

                for (int axis = rank - 1; axis >= 0; axis--) {
                    from[axis] = remainder % shape[axis];
                    remainder /= shape[axis];
                }

                int target = 0;

                for (int axis = 0; axis < rank; axis++) {
                    target = target * newShape[axis] + from[rank - 1 - axis];
                }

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
                    throw call.error("TypeError", "'" + kind + "' needs an array of numbers, but it holds a " + value.typeName() + ".", "Use numbers in the array.");
                }

                double number = value.asNumber();

                sum += number;
                low = Math.min(low, number);
                high = Math.max(high, number);
            }

            switch (kind) {
                case "sum": {
                    return sum;
                }

                case "average": {
                    return sum / data.length;
                }

                case "minimum": {
                    return low;
                }

                default: {
                    return high;
                }
            }
        }

        @Override
        public EppValue arithmetic(String operation, EppValue left, EppValue right, Call call) {
            NdArray first;

            if (left.isNative() && left.asNative() instanceof NdArray a) {
                first = a;
            } else {
                first = null;
            }

            NdArray second;

            if (right.isNative() && right.asNative() instanceof NdArray b) {
                second = b;
            } else {
                second = null;
            }

            if (first != null && second != null) {
                if (!Arrays.equals(first.shape, second.shape)) {
                    throw call.error("ValueError", "These arrays have different shapes (" + first.shapeText() + " and " + second.shapeText() + "), so they can't be combined.", "Math between two arrays needs the same shape.");
                }

                EppValue[] result = new EppValue[first.data.length];

                for (int i = 0; i < result.length; i++) {
                    result[i] = combine(operation, first.data[i], second.data[i], call);
                }

                return EppValue.nativeValue(new NdArray(first.shape.clone(), result));
            }

            NdArray array;

            if (first != null) {
                array = first;
            } else {
                array = second;
            }

            EppValue other;

            if (first != null) {
                other = right;
            } else {
                other = left;
            }

            if (other.isNative() || other.isList() || other.isGrid() || other.isObject()) {
                return null;
            }

            EppValue[] result = new EppValue[array.data.length];

            for (int i = 0; i < result.length; i++) {
                if (first != null) {
                    result[i] = combine(operation, array.data[i], other, call);
                } else {
                    result[i] = combine(operation, other, array.data[i], call);
                }
            }

            return EppValue.nativeValue(new NdArray(array.shape.clone(), result));
        }

        private static EppValue combine(String operation, EppValue a, EppValue b, Call call) {
            if (operation.equals("plus") && (a.isString() || b.isString())) {
                return EppValue.string(a.toString() + b.toString());
            }

            if (!a.isNumber() || !b.isNumber()) {
                EppValue bad;

                if (a.isNumber()) {
                    bad = b;
                } else {
                    bad = a;
                }

                throw call.error("TypeError", "Math on an array needs numbers, but found a " + bad.typeName() + ".", "Use numbers in the array.");
            }

            double x = a.asNumber();
            double y = b.asNumber();
            double answer;

            switch (operation) {
                case "plus": {
                    answer = x + y;
                    break;
                }

                case "minus": {
                    answer = x - y;
                    break;
                }

                case "times": {
                    answer = x * y;
                    break;
                }

                case "over": {
                    if (y == 0) {
                        throw call.error("MathError", "Division by zero is forbidden in polite company.", "Make sure the number after 'over' is not 0.");
                    }

                    answer = x / y;
                    break;
                }

                case "modulo": {
                    if (y == 0) {
                        throw call.error("MathError", "Division by zero is forbidden in polite company.", "Make sure the number after 'modulo' is not 0.");
                    }

                    answer = x % y;
                    break;
                }

                case "power": {
                    answer = Math.pow(x, y);
                    break;
                }

                case "root": {
                    answer = Math.pow(x, 1.0 / y);
                    break;
                }

                default: {
                    throw call.error("TypeError", "An array can't be used with '" + operation + "'.", "Use plus, minus, times, over, power, modulo, or root.");
                }
            }

            return EppValue.number(answer);
        }
    }

    final static class Stats {
        // TODO median?? if someone asks. nobody has asked
        private Stats() {
        }

        static EppValue of(String name, List<EppValue> items, Call call) {
            if (!List.of("sum", "product", "average", "largest", "smallest").contains(name)) {
                return null;
            }

            if (call.count() != 0) {
                throw call.error("ArityError", "'" + name + "' takes no values.", "Write it on its own.");
            }

            if (items.isEmpty() && !name.equals("sum") && !name.equals("product")) {
                throw call.error("ValueError", "There is nothing to take the " + name + " of.", "Add some numbers first.");
            }

            double result;

            if (name.equals("product")) {
                result = 1;
            } else {
                if (name.equals("largest")) {
                    result = Double.NEGATIVE_INFINITY;
                } else {
                    if (name.equals("smallest")) {
                        result = Double.POSITIVE_INFINITY;
                    } else {
                        result = 0;
                    }
                }
            }

            for (EppValue item : items) {
                if (!item.isNumber()) {
                    throw call.error("TypeError", "'" + name + "' only works on numbers, but found a " + item.typeName() + ".", "Keep only numbers in it.");
                }

                double number = item.asNumber();

                switch (name) {
                    case "product": {
                        result *= number;
                        break;
                    }

                    case "largest": {
                        result = Math.max(result, number);
                        break;
                    }

                    case "smallest": {
                        result = Math.min(result, number);
                        break;
                    }

                    default: {
                        result += number;
                        break;
                    }
                }
            }

            double answer;

            if (name.equals("average")) {
                answer = result / items.size();
            } else {
                answer = result;
            }

            return EppValue.number(answer);
        }
    }
}
