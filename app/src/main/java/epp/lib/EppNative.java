package epp.lib;

import java.util.List;

import epp.value.EppValue;

public interface EppNative {
    String typeName();

    default String display() {
        return "<" + typeName() + ">";
    }

    default EppNative copy() {
        return this;
    }

    default Object handle() {
        return this;
    }

    default EppValue getProperty(String name, Call call) {
        return null;
    }

    default boolean setProperty(String name, EppValue value, Call call) {
        return false;
    }

    default EppValue callMethod(String name, Call call) {
        return null;
    }

    default EppValue length(Call call) {
        return null;
    }

    default Boolean contains(EppValue item, Call call) {
        return null;
    }

    default EppValue item(Call call) {
        return null;
    }

    default List<EppValue> items(Call call) {
        return null;
    }

    default boolean setItem(EppValue value, Call call) {
        return false;
    }

    default EppValue arithmetic(String operation, EppValue left, EppValue right, Call call) {
        return null;
    }

    default void close() {
    }

    default int positions() {
        return 0;
    }

    default boolean change(String verb, Call call) {
        return false;
    }
}
