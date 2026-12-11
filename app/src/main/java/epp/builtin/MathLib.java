package epp.builtin;

import static epp.value.EppValue.number;

import epp.lib.EppLibrary;
import epp.lib.Library;

/** The standard math library: cite math. */
public class MathLib extends EppLibrary {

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
        lib.function("abs", 1, c -> number(Math.abs(c.number(0))));

        lib.function("min", 2, c -> number(Math.min(c.number(0), c.number(1))));
        lib.function("max", 2, c -> number(Math.max(c.number(0), c.number(1))));

        lib.function("random", 0, c -> number(Math.random()));
    }
}
