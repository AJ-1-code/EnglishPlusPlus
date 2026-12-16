package epp.lib;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import epp.value.EppValue;

/**
 * Everything one source file can see because of its cite sentences. The parser asks this
 * object about words it doesn't otherwise understand.
 */
public final class Syntax {

    /** A name a library provides: exactly one of function / constant / operand is set. */
    public record Binding(String library, FunctionRef function, EppValue constant, OperandParser operand) {}

    /** A custom sentence form registered by a library. */
    public record Hook<P>(String library, P parser) {}

    private final Map<String, Binding> bindings = new HashMap<>();
    private final Set<String> libraries = new HashSet<>();
    private final Set<String> keywords = new HashSet<>();
    private final Set<String> bindingWords = new HashSet<>();
    private final Map<String, Hook<VerbParser>> verbs = new HashMap<>();
    private final Map<String, Hook<StatementParser>> statements = new HashMap<>();
    private final Map<String, String> importedClasses = new HashMap<>();
    private final Map<String, String> importedConstants = new HashMap<>();
    private final Function<String, List<String>> hinter;

    // Qualified access ("math's sin"): each cited library can be named by its id, and by an alias.
    private final Map<String, String> qualifiers = new HashMap<>();
    private final Map<String, String> preferredQualifier = new HashMap<>();
    private final Map<String, Map<String, Binding>> members = new HashMap<>();
    private final Map<String, Set<String>> moduleConstants = new HashMap<>();
    // Names two cited libraries both provide: fine until used without saying which.
    private final Map<String, List<String>> ambiguous = new HashMap<>();

    /** @param hinter given a word, lists the libraries that provide it (used only for error hints). */
    public Syntax(Function<String, List<String>> hinter) {
        this.hinter = hinter;
    }

    public static Syntax empty() {
        return new Syntax(word -> List.of());
    }

    public boolean has(String libraryId) {
        return libraries.contains(libraryId);
    }

    /**
     * Make a library's names visible, unqualified and as "id's name". With an alias, "alias's name" works too.
     * Two libraries may provide the same name; using it unqualified is then an error that asks which one.
     */
    public void add(Library lib, String alias) {
        addQualifiers(lib.id(), alias);
        if (!libraries.add(lib.id())) return;

        for (String word : lib.keywords()) {
            if (bindingWords.contains(word)) {
                throw new LibraryException("'" + word + "' is a keyword of '" + lib.id()
                    + "' but is already used as a name by another library.");
            }
            keywords.add(word);
        }

        for (var entry : lib.functions().entrySet()) {
            put(entry.getKey(), new Binding(lib.id(), entry.getValue(), null, null));
        }
        for (var entry : lib.constants().entrySet()) {
            put(entry.getKey(), new Binding(lib.id(), null, entry.getValue(), null));
        }
        for (var entry : lib.operands().entrySet()) {
            put(entry.getKey(), new Binding(lib.id(), null, null, entry.getValue()));
        }
        for (var entry : lib.verbs().entrySet()) {
            Hook<VerbParser> existing = verbs.putIfAbsent(entry.getKey(), new Hook<>(lib.id(), entry.getValue()));
            if (existing != null) throw clash(entry.getKey(), existing.library(), lib.id());
        }
        for (var entry : lib.statements().entrySet()) {
            Hook<StatementParser> existing = statements.putIfAbsent(entry.getKey(), new Hook<>(lib.id(), entry.getValue()));
            if (existing != null) throw clash(entry.getKey(), existing.library(), lib.id());
        }
    }

    /** Make what an EPP library shares visible: its functions, essays and constants. */
    public void add(epp.runtime.Module module, String alias) {
        addQualifiers(module.name(), alias);
        if (!libraries.add(module.name())) return;

        moduleConstants.put(module.name(), module.sharedConstants());

        for (String name : module.sharedFunctions()) {
            put(name, new Binding(module.name(), module.functions().get(name), null, null));
        }
        for (String name : module.sharedClasses()) {
            String existing = importedClasses.putIfAbsent(name, module.name());
            if (existing != null) throw sharedClash("essay about " + name, existing, module.name());
        }
        for (String name : module.sharedConstants()) {
            String existing = importedConstants.putIfAbsent(name, module.name());
            if (existing != null) throw sharedClash("'" + name + "'", existing, module.name());
        }
    }

    private static LibraryException sharedClash(String what, String first, String second) {
        return new LibraryException(what + " is shared by both '" + first + "' and '" + second
            + "', so I can't tell which you mean.");
    }

    /** Names of essays that cited EPP libraries share. */
    public Set<String> importedClasses() {
        return importedClasses.keySet();
    }

    /** Names of 'the' constants that cited EPP libraries share. */
    public Set<String> importedConstants() {
        return importedConstants.keySet();
    }

    private static LibraryException clash(String word, String first, String second) {
        return new LibraryException("'" + word + "' is used as a keyword by both '" + first
            + "' and '" + second + "', so I can't tell which you mean.");
    }

    /** An extra name for a library that is already cited ("cite math. cite math as m."). */
    public void addAlias(String libraryId, String alias) {
        if (alias == null) return;
        addQualifier(alias, libraryId);
        preferredQualifier.put(libraryId, alias);
    }

    private void addQualifiers(String id, String alias) {
        addQualifier(id, id);
        preferredQualifier.putIfAbsent(id, id);

        if (alias != null) {
            addQualifier(alias, id);
            preferredQualifier.put(id, alias);
        }
    }

    private void addQualifier(String word, String id) {
        String existing = qualifiers.putIfAbsent(word, id);
        if (existing != null && !existing.equals(id)) {
            throw new LibraryException("'" + word + "' already names the library '" + existing + "'.");
        }
    }

    private void put(String name, Binding binding) {
        for (String word : name.split(" ")) {
            if (keywords.contains(word)) {
                throw new LibraryException("'" + word + "' is a keyword in one cited library but a name in '"
                    + binding.library() + "', so I can't tell which you mean.");
            }
            bindingWords.add(word);
        }

        members.computeIfAbsent(binding.library(), k -> new HashMap<>()).put(name, binding);

        Binding existing = bindings.putIfAbsent(name, binding);
        if (existing != null) {
            ambiguous.computeIfAbsent(name, k -> new java.util.ArrayList<>(List.of(existing.library())))
                .add(binding.library());
        }
    }

    /** If two cited libraries provide this name: how to write each one's version ("math's sin"). */
    public List<String> ambiguousQualifiers(String name) {
        List<String> libraries = ambiguous.get(name);
        if (libraries == null) return null;

        List<String> result = new java.util.ArrayList<>();
        for (String id : libraries) result.add(preferredQualifier.getOrDefault(id, id));
        return result;
    }

    /** Is this word the name (or alias) of a cited library? */
    public boolean isQualifier(String word) {
        return qualifiers.containsKey(word);
    }

    /** A function, constant or operand of the library this word names, or null. */
    public Binding member(String qualifier, String name) {
        String id = qualifiers.get(qualifier);
        Map<String, Binding> all = id == null ? null : members.get(id);
        return all == null ? null : all.get(name);
    }

    /** Is this a constant shared by the EPP library this word names? */
    public boolean isSharedConstant(String qualifier, String name) {
        String id = qualifiers.get(qualifier);
        Set<String> constants = id == null ? null : moduleConstants.get(id);
        return constants != null && constants.contains(name);
    }

    /** Names the library this word refers to provides, for error hints. */
    public List<String> membersOf(String qualifier) {
        String id = qualifiers.get(qualifier);
        List<String> names = new java.util.ArrayList<>();
        if (id != null && members.containsKey(id)) names.addAll(members.get(id).keySet());
        if (id != null && moduleConstants.containsKey(id)) names.addAll(moduleConstants.get(id));
        java.util.Collections.sort(names);
        return names;
    }

    /** Words libraries ask to reserve. The lexer turns them into keyword tokens. */
    public Set<String> keywords() {
        return keywords;
    }

    public Hook<VerbParser> verb(String word) {
        return verbs.get(word);
    }

    public Hook<StatementParser> statement(String word) {
        return statements.get(word);
    }

    public Binding lookup(String name) {
        return bindings.get(name);
    }

    /** Libraries (cited or not) that provide this word. */
    public List<String> librariesProviding(String word) {
        return hinter.apply(word);
    }
}
