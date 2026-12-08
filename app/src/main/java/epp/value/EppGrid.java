package epp.value;

import java.util.Arrays;

// A fixed-size rows x cols table, stored row by row. Indexes start at 0.
public final class EppGrid {

    public final int rows;
    public final int cols;
    private final EppValue[] cells;

    public EppGrid(int rows, int cols, EppValue fill) {
        this.rows = rows;
        this.cols = cols;
        this.cells = new EppValue[rows * cols];
        Arrays.fill(cells, fill);
    }

    public EppValue get(int row, int col) {
        return cells[row * cols + col];
    }

    public void set(int row, int col, EppValue value) {
        cells[row * cols + col] = value;
    }

    public EppValue getFlat(int index) {
        return cells[index];
    }

    public void setFlat(int index, EppValue value) {
        cells[index] = value;
    }

    public int size() {
        return cells.length;
    }

    public EppGrid copy() {
        EppGrid copy = new EppGrid(rows, cols, null);
        for (int i = 0; i < cells.length; i++) {
            copy.cells[i] = cells[i].copyForAssignment();
        }
        return copy;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder("[");
        for (int r = 0; r < rows; r++) {
            if (r > 0) out.append(", ");
            out.append("[");
            for (int c = 0; c < cols; c++) {
                if (c > 0) out.append(", ");
                out.append(get(r, c));
            }
            out.append("]");
        }
        return out.append("]").toString();
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof EppGrid other
            && rows == other.rows
            && cols == other.cols
            && Arrays.equals(cells, other.cells);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * rows + cols) + Arrays.hashCode(cells);
    }
}
