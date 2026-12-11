package epp.lib;

import epp.value.EppValue;

/** The Java body of a library function. */
@FunctionalInterface
public interface NativeFunction {
    EppValue apply(Call call);
}
