package epp.lib;

import java.util.List;

import epp.value.EppValue;

@FunctionalInterface
public interface ShapeFactory {
    EppValue create(Call call, List<EppValue> dimensions, List<EppValue> items, EppValue fill);
}
