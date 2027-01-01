package epp.lib;

import java.util.List;

import epp.value.EppValue;

@FunctionalInterface
public interface CollectionFactory {
    EppValue create(Call call, List<EppValue> items);
}
