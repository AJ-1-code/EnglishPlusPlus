package epp.lib;

import epp.value.EppValue;

@FunctionalInterface
public interface NativeFunction {
    EppValue apply(Call call);
}
