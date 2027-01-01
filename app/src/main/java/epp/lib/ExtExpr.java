package epp.lib;

import epp.value.EppValue;

@FunctionalInterface
public interface ExtExpr {
    EppValue eval(Context ctx);
}
