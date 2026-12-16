package epp.lib;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

import epp.value.EppValue;

/**
 * Describes an EPP type backed by an ordinary Java class {@code T}. You get one from
 * {@link Library#type}, then add what you need:
 *
 * <pre>
 * lib.type("player", Player.class)
 *    .create(c -> new Player())
 *    .numberProperty("x", p -> p.x, (p, v) -> p.x = v)
 *    .method("move", 2, (p, c) -> { p.x += c.number(0); return EppValue.NOTHING; });
 * </pre>
 *
 * In EPP that gives: {@code a hero equals player. hero's x equals 10. hero move using 1 and 2.}
 */
public final class TypeBuilder<T> {

    /** Writes a property. Report problems with {@code call.error(...)}. */
    @FunctionalInterface
    public interface Setter<T> {
        void set(T self, EppValue value, Call call);
    }

    /** The body of a method (or of "item"): {@code call} holds the arguments. */
    @FunctionalInterface
    public interface MethodBody<T> {
        EppValue apply(T self, Call call);
    }

    private record Property<T>(Function<T, EppValue> getter, Setter<T> setter) {}

    private record Method<T>(int arity, MethodBody<T> body) {}

    private final Library library;
    private final String name;
    private final Class<T> javaType;

    private final Map<String, Property<T>> properties = new LinkedHashMap<>();
    private final Map<String, Method<T>> methods = new LinkedHashMap<>();

    private Function<T, String> display;
    private Function<T, Object> equalKey;
    private UnaryOperator<T> copier;
    private Consumer<T> closer;
    private ToIntFunction<T> length;
    private BiPredicate<T, EppValue> contains;
    private MethodBody<T> item;
    private Function<T, List<EppValue>> items;

    TypeBuilder(Library library, String name, Class<T> javaType) {
        this.library = library;
        this.name = name;
        this.javaType = javaType;
    }

    public String name() { return name; }

    // creating values

    /** "player" creates a new one. */
    public TypeBuilder<T> create(Function<Call, T> factory) {
        return create(0, factory);
    }

    /** "player using 1 and 2" creates one from {@code arity} values. */
    public TypeBuilder<T> create(int arity, Function<Call, T> factory) {
        library.addConstructor(name, arity, c -> {
            T created = factory.apply(c);
            if (created == null) throw c.error("LibraryError", "The library couldn't create a " + name + ".", "This is a problem inside the library.");
            return wrap(created);
        });
        return this;
    }

    /**
     * Create values with custom syntax instead of {@link #create}: the type's name starts the expression,
     * and your parser reads the rest. Example: {@code dictionary with 1 as "a"}.
     */
    public TypeBuilder<T> syntax(OperandParser parser) {
        library.addTypeOperand(name, parser);
        return this;
    }

    /** Turn a Java object into an EPP value of this type. Use it in your own functions and methods. */
    public EppValue wrap(T handle) {
        return EppValue.nativeValue(new NativeObject<>(this, Objects.requireNonNull(handle)));
    }

    /** The Java object behind an EPP value of this type, or null if the value is something else. */
    public T unwrap(EppValue value) {
        if (!value.isNative()) return null;
        Object handle = value.asNative().handle();
        return javaType.isInstance(handle) ? javaType.cast(handle) : null;
    }

    // properties

    /** A property of any kind. Pass a setter to make it writable. */
    public TypeBuilder<T> property(String propertyName, Function<T, EppValue> getter, Setter<T> setter) {
        properties.put(Library.checkName(propertyName), new Property<>(getter, setter));
        return this;
    }

    /** A read-only property. */
    public TypeBuilder<T> property(String propertyName, Function<T, EppValue> getter) {
        return property(propertyName, getter, null);
    }

    public TypeBuilder<T> numberProperty(String propertyName, ToDoubleFunction<T> getter, ObjDoubleSetter<T> setter) {
        String key = Library.checkName(propertyName);
        return property(key, self -> EppValue.number(getter.applyAsDouble(self)), (self, value, call) -> {
            if (!value.isNumber()) throw wrongPropertyType(call, key, "a number", value);
            setter.set(self, value.asNumber());
        });
    }

    public TypeBuilder<T> numberProperty(String propertyName, ToDoubleFunction<T> getter) {
        return property(propertyName, self -> EppValue.number(getter.applyAsDouble(self)));
    }

    public TypeBuilder<T> stringProperty(String propertyName, Function<T, String> getter, BiConsumer<T, String> setter) {
        String key = Library.checkName(propertyName);
        return property(key, self -> EppValue.string(getter.apply(self)), (self, value, call) -> {
            if (!value.isString()) throw wrongPropertyType(call, key, "text", value);
            setter.accept(self, value.asString());
        });
    }

    public TypeBuilder<T> stringProperty(String propertyName, Function<T, String> getter) {
        return property(propertyName, self -> EppValue.string(getter.apply(self)));
    }

    @FunctionalInterface
    public interface ObjDoubleSetter<T> {
        void set(T self, double value);
    }

    private epp.errors.EppError wrongPropertyType(Call call, String property, String expected, EppValue value) {
        return call.error("TypeError",
            "The '" + property + "' of a " + name + " must be " + expected + ", but this is a " + value.typeName() + ".",
            "Give it " + expected + ".");
    }

    // methods

    /** "hero move using 1 and 2." Arity is the number of values after 'using'. */
    public TypeBuilder<T> method(String methodName, int arity, MethodBody<T> body) {
        methods.put(Library.checkName(methodName), new Method<>(arity, body));
        return this;
    }

    //  behavior

    /** How a value prints. */
    public TypeBuilder<T> display(Function<T, String> display) {
        this.display = display;
        return this;
    }

    /** Two values are equal when this key is equal. Without it, they are equal when the Java objects are. */
    public TypeBuilder<T> equalBy(Function<T, Object> key) {
        this.equalKey = key;
        return this;
    }

    /** Give the type value semantics: assigning or passing it makes a copy, like lists. Without it, it is shared. */
    public TypeBuilder<T> copyWith(UnaryOperator<T> copier) {
        this.copier = copier;
        return this;
    }

    /** What "close x." does. */
    public TypeBuilder<T> onClose(Consumer<T> closer) {
        this.closer = closer;
        return this;
    }

    // ollection behaviour (optional)

    /** "length of x". */
    public TypeBuilder<T> length(ToIntFunction<T> length) {
        this.length = length;
        return this;
    }

    /** "x contains y". */
    public TypeBuilder<T> contains(BiPredicate<T, EppValue> contains) {
        this.contains = contains;
        return this;
    }

    /** "item 2 of x" / "x get 2". The index is {@code call.arg(0)}. */
    public TypeBuilder<T> item(MethodBody<T> item) {
        this.item = item;
        return this;
    }

    /** "for each in x". */
    public TypeBuilder<T> items(Function<T, List<EppValue>> items) {
        this.items = items;
        return this;
    }

    private static final class NativeObject<T> implements EppNative {
        private final TypeBuilder<T> type;
        private final T handle;

        NativeObject(TypeBuilder<T> type, T handle) {
            this.type = type;
            this.handle = handle;
        }

        @Override public String typeName() { return type.name; }

        @Override public Object handle() { return handle; }

        @Override
        public String display() {
            return type.display != null ? type.display.apply(handle) : EppNative.super.display();
        }

        @Override
        public EppNative copy() {
            return type.copier == null ? this : new NativeObject<>(type, type.copier.apply(handle));
        }

        @Override
        public EppValue getProperty(String property, Call call) {
            Property<T> p = type.properties.get(property);
            return p == null ? null : p.getter().apply(handle);
        }

        @Override
        public boolean setProperty(String property, EppValue value, Call call) {
            Property<T> p = type.properties.get(property);
            if (p == null) return false;

            if (p.setter() == null) {
                throw call.error("ImmutabilityError",
                    "The '" + property + "' of a " + type.name + " cannot be changed.",
                    "It is read-only.");
            }

            p.setter().set(handle, value, call);
            return true;
        }

        @Override
        public EppValue callMethod(String method, Call call) {
            Method<T> m = type.methods.get(method);
            if (m == null) return null;

            if (call.count() != m.arity()) {
                throw call.error("ArityError",
                    "'" + method + "' needs " + m.arity() + " value" + (m.arity() == 1 ? "" : "s")
                        + ", but got " + call.count() + ".",
                    m.arity() == 0 ? "Call it without 'using'." : "Write: ... " + method + " using ...");
            }

            EppValue result = m.body().apply(handle, call);
            return result == null ? EppValue.NOTHING : result;
        }

        @Override
        public EppValue length(Call call) {
            return type.length == null ? null : EppValue.number(type.length.applyAsInt(handle));
        }

        @Override
        public Boolean contains(EppValue candidate, Call call) {
            return type.contains == null ? null : type.contains.test(handle, candidate);
        }

        @Override
        public EppValue item(Call call) {
            return type.item == null ? null : type.item.apply(handle, call);
        }

        @Override
        public List<EppValue> items(Call call) {
            return type.items == null ? null : type.items.apply(handle);
        }

        @Override
        public void close() {
            if (type.closer != null) type.closer.accept(handle);
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof NativeObject<?> that) || that.type != type) return false;

            @SuppressWarnings("unchecked")
            T theirs = (T) that.handle;

            return type.equalKey == null
                ? handle.equals(theirs)
                : Objects.equals(type.equalKey.apply(handle), type.equalKey.apply(theirs));
        }

        @Override
        public int hashCode() {
            return type.equalKey == null ? handle.hashCode() : Objects.hashCode(type.equalKey.apply(handle));
        }
    }
}
