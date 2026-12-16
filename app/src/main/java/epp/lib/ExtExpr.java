package epp.lib;

import epp.value.EppValue;

/** A custom expression that is ready to run. */
@FunctionalInterface
public interface ExtExpr {
    EppValue eval(Context ctx);
}
