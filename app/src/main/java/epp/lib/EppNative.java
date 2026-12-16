package epp.lib;

import java.util.List;

import epp.value.EppValue;

/**
 * A custom value implemented in Java. Most libraries never implement this directly: they describe a
 * plain Java class with {@link TypeBuilder} instead. Implement it yourself when you want full control,
 * for example for a dictionary.
 *
 * Every hook receives a {@link Call}, which carries the user's source location, so
 * {@code call.error(...)} reports a mistake in the right place.
 *
 * Hooks that return {@code null} mean "this value doesn't support that", and EPP reports a normal error.
 */
public interface EppNative {

    /** The name shown by "type of" and in error messages, like "player". */
    String typeName();

    /** How the value prints. */
    default String display() {
        return "<" + typeName() + ">";
    }

    /**
     * Called whenever the value is assigned, passed or returned. Return {@code this} to share one value
     * (like essays do), or a copy to give it value semantics (like lists do).
     */
    default EppNative copy() {
        return this;
    }

    /** The Java object behind this value, used by {@link Call#nativeOf}. */
    default Object handle() {
        return this;
    }

    /** "hero's x". Return null if there is no such property. */
    default EppValue getProperty(String name, Call call) {
        return null;
    }

    /** "hero's x equals 10." Return false if there is no such property. */
    default boolean setProperty(String name, EppValue value, Call call) {
        return false;
    }

    /** "hero move using 1 and 2." The arguments are in {@code call}. Return null if there is no such method. */
    default EppValue callMethod(String name, Call call) {
        return null;
    }

    /** "length of x". */
    default EppValue length(Call call) {
        return null;
    }

    /** "x contains y". */
    default Boolean contains(EppValue item, Call call) {
        return null;
    }

    /** "item 2 of x" and "x get 2". The index (and, for grids, the column) are the call's arguments. */
    default EppValue item(Call call) {
        return null;
    }

    /** "for each in x". */
    default List<EppValue> items(Call call) {
        return null;
    }

    /** "x set at using 1, 0 to 5." The positions are the call's arguments. Return false if not supported. */
    default boolean setItem(EppValue value, Call call) {
        return false;
    }

    /**
     * Math with this value on either side ("x times 2", "10 minus x"). {@code operation} is the word:
     * plus, minus, times, over, power, root, or modulo. Return null if not supported.
     */
    default EppValue arithmetic(String operation, EppValue left, EppValue right, Call call) {
        return null;
    }

    /** "close x." */
    default void close() {}
}
