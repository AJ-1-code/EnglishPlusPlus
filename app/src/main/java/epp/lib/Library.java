package epp.lib;

import epp.lib.Loading.FunctionRef;

import java.util.LinkedHashMap;
import java.util.Map;

import epp.reader.Lexer;
import epp.value.EppValue;

public final class Library {
    private final String id;
    private final Map<String, FunctionRef> functions = new LinkedHashMap<>();
    private final Map<String, EppValue> constants = new LinkedHashMap<>();
    private final java.util.Set<String> types = new java.util.HashSet<>();
    private final Map<String, OperandParser> operands = new LinkedHashMap<>();
    private final Map<String, VerbParser> verbs = new LinkedHashMap<>();
    private final Map<String, StatementParser> statements = new LinkedHashMap<>();
    private final java.util.Set<String> keywords = new java.util.LinkedHashSet<>();
    private final Map<String, CollectionFactory> collections = new LinkedHashMap<>();
    private final Map<String, ShapeFactory> shapes = new LinkedHashMap<>();

    public Library collection(String word, CollectionFactory factory) {
        String key = keywordName(word);

        if (collections.putIfAbsent(key, factory) != null) {
            throw new LibraryException("Library '" + id + "' registers '" + key + "' twice.");
        }

        return this;
    }

    public Library shape(String word, ShapeFactory factory) {
        String key = keywordName(word);

        if (shapes.putIfAbsent(key, factory) != null) {
            throw new LibraryException("Library '" + id + "' registers '" + key + "' twice.");
        }

        return this;
    }

    Map<String, CollectionFactory> collections() {
        return collections;
    }

    Map<String, ShapeFactory> shapes() {
        return shapes;
    }

    Library(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public Library function(String name, int arity, NativeFunction body) {
        String key = checkName(name);

        if (arity < 0) {
            throw new LibraryException("Function '" + key + "' has a negative arity.");
        }

        if (body == null) {
            throw new LibraryException("Function '" + key + "' has no body.");
        }

        claim(key);
        functions.put(key, new FunctionRef(key, arity, body));

        return this;
    }

    public Library constant(String name, EppValue value) {
        String key = checkName(name);

        if (value == null) {
            throw new LibraryException("Constant '" + key + "' has no value.");
        }

        claim(key);
        constants.put(key, value);

        return this;
    }

    public Library keyword(String word) {
        if ("as".equals(word)) {
            return this;
        }

        keywords.add(keywordName(word));

        return this;
    }

    public Library operand(String name, OperandParser parser) {
        String key = checkName(name);

        if (parser == null) {
            throw new LibraryException("Operand '" + key + "' has no parser.");
        }

        claim(key);
        operands.put(key, parser);

        return this;
    }

    public Library verb(String word, VerbParser parser) {
        String key = keywordName(word);

        if (parser == null) {
            throw new LibraryException("Verb '" + key + "' has no parser.");
        }

        if (verbs.putIfAbsent(key, parser) != null) {
            throw new LibraryException("Library '" + id + "' registers the verb '" + key + "' twice.");
        }

        keywords.add(key);

        return this;
    }

    public Library statement(String word, StatementParser parser) {
        String key = keywordName(word);

        if (parser == null) {
            throw new LibraryException("Statement '" + key + "' has no parser.");
        }

        if (statements.putIfAbsent(key, parser) != null) {
            throw new LibraryException("Library '" + id + "' registers the statement '" + key + "' twice.");
        }

        keywords.add(key);

        return this;
    }

    private static String keywordName(String word) {
        String key = checkName(word);

        if (key.contains(" ")) {
            throw new LibraryException("A keyword must be a single word, but '" + key + "' has several.");
        }

        return key;
    }

    void addTypeOperand(String typeName, OperandParser parser) {
        if (functions.containsKey(typeName) || operands.containsKey(typeName)) {
            throw new LibraryException("Type '" + typeName + "' has two ways of being created.");
        }

        operands.put(typeName, parser);
    }

    public <T> TypeBuilder<T> type(String name, Class<T> javaType) {
        String key = checkName(name);

        claim(key);
        types.add(key);

        return new TypeBuilder<>(this, key, javaType);
    }

    void addConstructor(String typeName, int arity, NativeFunction body) {
        if (arity < 0) {
            throw new LibraryException("Constructor '" + typeName + "' has a negative arity.");
        }

        if (functions.containsKey(typeName) || operands.containsKey(typeName)) {
            throw new LibraryException("Type '" + typeName + "' has two ways of being created.");
        }

        functions.put(typeName, new FunctionRef(typeName, arity, body));
    }

    Map<String, FunctionRef> functions() {
        return functions;
    }

    Map<String, EppValue> constants() {
        return constants;
    }

    Map<String, OperandParser> operands() {
        return operands;
    }

    Map<String, VerbParser> verbs() {
        return verbs;
    }

    Map<String, StatementParser> statements() {
        return statements;
    }

    java.util.Set<String> keywords() {
        return keywords;
    }

    private void claim(String key) {
        if (functions.containsKey(key) || constants.containsKey(key) || types.contains(key) || operands.containsKey(key)) {
            throw new LibraryException("Library '" + id + "' registers '" + key + "' twice.");
        }
    }

    static String checkName(String name) {
        if (name == null || name.isBlank()) {
            throw new LibraryException("A library name cannot be empty.");
        }

        String key = String.join(" ", name.trim().toLowerCase().split("\\s+"));

        for (String word : key.split(" ")) {
            if (!word.matches("[a-z][a-z0-9_]*")) {
                throw new LibraryException("'" + key + "' is not a valid name: use letters, digits and underscores, starting with a letter.");
            }

            if (Lexer.isReservedWord(word)) {
                throw new LibraryException("'" + word + "' (in '" + key + "') is already a word in EPP and can't be used as a library name.");
            }
        }

        return key;
    }
}
