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

public final class TypeBuilder<T> {
    // for library people. dont touch the generics.
    @FunctionalInterface
    public interface Setter<T> {
        void set(T self, EppValue value, Call call);
    }

    @FunctionalInterface
    public interface MethodBody<T> {
        EppValue apply(T self, Call call);
    }

    private static final class Property<T> {
        private final Function<T, EppValue> getter;
        private final Setter<T> setter;

        Property(Function<T, EppValue> getter, Setter<T> setter) {
            this.getter = getter;
            this.setter = setter;
        }

        public Function<T, EppValue> getter() {
            return getter;
        }

        public Setter<T> setter() {
            return setter;
        }
    }

    private static final class Method<T> {
        private final int arity;
        private final MethodBody<T> body;

        Method(int arity, MethodBody<T> body) {
            this.arity = arity;
            this.body = body;
        }

        public int arity() {
            return arity;
        }

        public MethodBody<T> body() {
            return body;
        }
    }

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

    public String name() {
        return name;
    }

    public TypeBuilder<T> create(Function<Call, T> factory) {
        return create(0, factory);
    }

    public TypeBuilder<T> create(int arity, Function<Call, T> factory) {
        library.addConstructor(name, arity, c -> {
            T created = factory.apply(c);

            if (created == null) {
                throw c.error("LibraryError", "The library couldn't create a " + name + ".", "This is a problem inside the library.");
            }

            return wrap(created);
        });
        return this;
    }

    public TypeBuilder<T> syntax(OperandParser parser) {
        library.addTypeOperand(name, parser);
        return this;
    }

    public EppValue wrap(T handle) {
        return EppValue.nativeValue(new NativeObject<>(this, Objects.requireNonNull(handle)));
    }

    public T unwrap(EppValue value) {
        if (!value.isNative()) {
            return null;
        }

        Object handle = value.asNative().handle();

        if (javaType.isInstance(handle)) {
            return javaType.cast(handle);
        } else {
            return null;
        }
    }

    public TypeBuilder<T> property(String propertyName, Function<T, EppValue> getter, Setter<T> setter) {
        properties.put(Library.checkName(propertyName), new Property<>(getter, setter));
        return this;
    }

    public TypeBuilder<T> property(String propertyName, Function<T, EppValue> getter) {
        return property(propertyName, getter, null);
    }

    public TypeBuilder<T> numberProperty(String propertyName, ToDoubleFunction<T> getter, ObjDoubleSetter<T> setter) {
        String key = Library.checkName(propertyName);

        return property(key, self -> EppValue.number(getter.applyAsDouble(self)), (self, value, call) -> {
            if (!value.isNumber()) {
                throw wrongPropertyType(call, key, "a number", value);
            }

            setter.set(self, value.asNumber());
        });
    }

    public TypeBuilder<T> numberProperty(String propertyName, ToDoubleFunction<T> getter) {
        return property(propertyName, self -> EppValue.number(getter.applyAsDouble(self)));
    }

    public TypeBuilder<T> stringProperty(String propertyName, Function<T, String> getter, BiConsumer<T, String> setter) {
        String key = Library.checkName(propertyName);

        return property(key, self -> EppValue.string(getter.apply(self)), (self, value, call) -> {
            if (!value.isString()) {
                throw wrongPropertyType(call, key, "text", value);
            }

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
        return call.error("TypeError", "The '" + property + "' of a " + name + " must be " + expected + ", but this is a " + value.typeName() + ".", "Give it " + expected + ".");
    }

    public TypeBuilder<T> method(String methodName, int arity, MethodBody<T> body) {
        methods.put(Library.checkName(methodName), new Method<>(arity, body));
        return this;
    }

    public TypeBuilder<T> display(Function<T, String> display) {
        this.display = display;
        return this;
    }

    public TypeBuilder<T> equalBy(Function<T, Object> key) {
        this.equalKey = key;
        return this;
    }

    public TypeBuilder<T> copyWith(UnaryOperator<T> copier) {
        this.copier = copier;
        return this;
    }

    public TypeBuilder<T> onClose(Consumer<T> closer) {
        this.closer = closer;
        return this;
    }

    public TypeBuilder<T> length(ToIntFunction<T> length) {
        this.length = length;
        return this;
    }

    public TypeBuilder<T> contains(BiPredicate<T, EppValue> contains) {
        this.contains = contains;
        return this;
    }

    public TypeBuilder<T> item(MethodBody<T> item) {
        this.item = item;
        return this;
    }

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

        @Override
        public String typeName() {
            return type.name;
        }

        @Override
        public Object handle() {
            return handle;
        }

        @Override
        public String display() {
            if (type.display != null) {
                return type.display.apply(handle);
            } else {
                return EppNative.super.display();
            }
        }

        @Override
        public EppNative copy() {
            if (type.copier == null) {
                return this;
            } else {
                return new NativeObject<>(type, type.copier.apply(handle));
            }
        }

        @Override
        public EppValue getProperty(String property, Call call) {
            Property<T> p = type.properties.get(property);

            if (p == null) {
                return null;
            } else {
                return p.getter().apply(handle);
            }
        }

        @Override
        public boolean setProperty(String property, EppValue value, Call call) {
            Property<T> p = type.properties.get(property);

            if (p == null) {
                return false;
            }

            if (p.setter() == null) {
                throw call.error("ImmutabilityError", "The '" + property + "' of a " + type.name + " cannot be changed.", "It is read-only.");
            }

            p.setter().set(handle, value, call);

            return true;
        }

        @Override
        public EppValue callMethod(String method, Call call) {
            Method<T> m = type.methods.get(method);

            if (m == null) {
                return null;
            }

            if (call.count() != m.arity()) {
                String s2;

                if (m.arity() == 1) {
                    s2 = "";
                } else {
                    s2 = "s";
                }

                String help;

                if (m.arity() == 0) {
                    help = "Call it without 'using'.";
                } else {
                    help = "Write: ... " + method + " using ...";
                }

                throw call.error("ArityError", "'" + method + "' needs " + m.arity() + " value" + s2 + ", but got " + call.count() + ".", help);
            }

            EppValue result = m.body().apply(handle, call);

            if (result == null) {
                return EppValue.NOTHING;
            } else {
                return result;
            }
        }

        @Override
        public EppValue length(Call call) {
            if (type.length == null) {
                return null;
            } else {
                return EppValue.number(type.length.applyAsInt(handle));
            }
        }

        @Override
        public Boolean contains(EppValue candidate, Call call) {
            if (type.contains == null) {
                return null;
            } else {
                return type.contains.test(handle, candidate);
            }
        }

        @Override
        public EppValue item(Call call) {
            if (type.item == null) {
                return null;
            } else {
                return type.item.apply(handle, call);
            }
        }

        @Override
        public List<EppValue> items(Call call) {
            if (type.items == null) {
                return null;
            } else {
                return type.items.apply(handle);
            }
        }

        @Override
        public void close() {
            if (type.closer != null) {
                type.closer.accept(handle);
            }
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }

            if (!(other instanceof NativeObject<?> that) || that.type != type) {
                return false;
            }

            @SuppressWarnings("unchecked") T theirs = (T) that.handle;

            if (type.equalKey == null) {
                return handle.equals(theirs);
            } else {
                return Objects.equals(type.equalKey.apply(handle), type.equalKey.apply(theirs));
            }
        }

        @Override
        public int hashCode() {
            if (type.equalKey == null) {
                return handle.hashCode();
            } else {
                return Objects.hashCode(type.equalKey.apply(handle));
            }
        }
    }
}
