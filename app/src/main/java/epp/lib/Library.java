package epp.lib;

import java.util.LinkedHashMap;
import java.util.Map;

import epp.reader.Lexer;
import epp.value.EppValue;

/** What a library offers. An {@link EppLibrary} fills one of these in {@code register}. */
public final class Library {

    private final String id;
    private final Map<String, FunctionRef> functions = new LinkedHashMap<>();
    private final Map<String, EppValue> constants = new LinkedHashMap<>();
    private final java.util.Set<String> types = new java.util.HashSet<>();
    private final Map<String, OperandParser> operands = new LinkedHashMap<>();
    private final Map<String, VerbParser> verbs = new LinkedHashMap<>();
    private final Map<String, StatementParser> statements = new LinkedHashMap<>();
    private final java.util.Set<String> keywords = new java.util.LinkedHashSet<>();

    Library(String id) {
        this.id = id;
    }

    public String id() { return id; }

    /**
     * Add a function. Names may be several words ("create player"). Arity 0 is called by its
     * bare name, 1 as "name value", and any arity as "name using a, b, and c".
     */
    public Library function(String name, int arity, NativeFunction body) {
        String key = checkName(name);
        if (arity < 0) throw new LibraryException("Function '" + key + "' has a negative arity.");
        if (body == null) throw new LibraryException("Function '" + key + "' has no body.");
        claim(key);
        functions.put(key, new FunctionRef(key, arity, body));
        return this;
    }

    /** Add a constant, like pi. */
    public Library constant(String name, EppValue value) {
        String key = checkName(name);
        if (value == null) throw new LibraryException("Constant '" + key + "' has no value.");
        claim(key);
        constants.put(key, value);
        return this;
    }

    /**
     * Reserve a word so EPP treats it as punctuation-like syntax, for files that cite this library.
     * You need this for marker words your syntax reads (like "as" in {@code 1 as "one"}). Words you add
     * with {@link #verb} and {@link #statement} are reserved automatically.
     */
    public Library keyword(String word) {
        keywords.add(keywordName(word));
        return this;
    }

    /**
     * A custom expression that starts with this word (several words are allowed). After the word is consumed,
     * your parser reads the rest. Example: {@code dictionary with 1 as "a", 2 as "b"}.
     */
    public Library operand(String name, OperandParser parser) {
        String key = checkName(name);
        if (parser == null) throw new LibraryException("Operand '" + key + "' has no parser.");
        claim(key);
        operands.put(key, parser);
        return this;
    }

    /**
     * A custom sentence of the form "target verb ...". The verb becomes a reserved word. Example:
     * {@code my dict define 4 as "x".}
     */
    public Library verb(String word, VerbParser parser) {
        String key = keywordName(word);
        if (parser == null) throw new LibraryException("Verb '" + key + "' has no parser.");
        if (verbs.putIfAbsent(key, parser) != null) throw new LibraryException("Library '" + id + "' registers the verb '" + key + "' twice.");
        keywords.add(key);
        return this;
    }

    /** A custom sentence that begins with this word, which becomes a reserved word. */
    public Library statement(String word, StatementParser parser) {
        String key = keywordName(word);
        if (parser == null) throw new LibraryException("Statement '" + key + "' has no parser.");
        if (statements.putIfAbsent(key, parser) != null) throw new LibraryException("Library '" + id + "' registers the statement '" + key + "' twice.");
        keywords.add(key);
        return this;
    }

    private static String keywordName(String word) {
        String key = checkName(word);
        if (key.contains(" ")) throw new LibraryException("A keyword must be a single word, but '" + key + "' has several.");
        return key;
    }

    /** Registers the custom syntax that creates a value of a type. The type already owns the name. */
    void addTypeOperand(String typeName, OperandParser parser) {
        if (functions.containsKey(typeName) || operands.containsKey(typeName)) {
            throw new LibraryException("Type '" + typeName + "' has two ways of being created.");
        }
        operands.put(typeName, parser);
    }

    /**
     * Add a custom type backed by the Java class {@code javaType}. Returns a builder for its
     * constructor, properties and methods. The type's name is also the word that creates one.
     */
    public <T> TypeBuilder<T> type(String name, Class<T> javaType) {
        String key = checkName(name);
        claim(key);
        types.add(key);
        return new TypeBuilder<>(this, key, javaType);
    }

    /** Registers the function that creates a value of a type. The type already owns the name. */
    void addConstructor(String typeName, int arity, NativeFunction body) {
        if (arity < 0) throw new LibraryException("Constructor '" + typeName + "' has a negative arity.");
        if (functions.containsKey(typeName) || operands.containsKey(typeName)) {
            throw new LibraryException("Type '" + typeName + "' has two ways of being created.");
        }
        functions.put(typeName, new FunctionRef(typeName, arity, body));
    }

    Map<String, FunctionRef> functions() { return functions; }

    Map<String, EppValue> constants() { return constants; }

    Map<String, OperandParser> operands() { return operands; }

    Map<String, VerbParser> verbs() { return verbs; }

    Map<String, StatementParser> statements() { return statements; }

    java.util.Set<String> keywords() { return keywords; }

    private void claim(String key) {
        if (functions.containsKey(key) || constants.containsKey(key) || types.contains(key) || operands.containsKey(key)) {
            throw new LibraryException("Library '" + id + "' registers '" + key + "' twice.");
        }
    }

    /** Names are lowercase words separated by single spaces; no word may already mean something in EPP. */
    static String checkName(String name) {
        if (name == null || name.isBlank()) throw new LibraryException("A library name cannot be empty.");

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
