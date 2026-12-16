package epp.reader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A table of "say it this way too" rules. Each rule rewrites a word, a symbol, or a short phrase into the
 * standard EPP tokens before the parser ever sees them, so the parser never knows which dialect is in use:
 * "set to" means "equals", "added" means "add", a pirate says "be" for "equals", and the code dialect
 * writes "=" for "equals", "{" for "do", and ";" for ".".
 *
 * Rules come from small text files, one rule per line:
 *
 *     # a comment
 *     equals = equal, becomes, will be, set to
 *     do     = {
 *     .      = ;
 *     -      = //
 *
 * The left side is standard EPP: one or more words, or one of the standard symbols
 * ( . , ( ) ). The right side lists the other ways to say it, separated by commas; each is one or more
 * words or symbols separated by spaces.
 *
 * A lone "-" on the left side means the comment marker. Listing other markers for it replaces the standard
 * "-" (so a dialect can use "//" for comments and "-" for minus).
 */
public final class Vocabulary {

    /** Rewrite {@code from} (what the user typed) into {@code to} (standard EPP tokens). */
    public record Rule(List<String> from, List<String> to) {}

    /** A problem in a vocabulary file. */
    public static final class VocabularyException extends RuntimeException {
        public VocabularyException(String message) {
            super(message);
        }
    }

    /** The standard symbols a rule may rewrite something into. */
    private static final Set<String> STANDARD_SYMBOLS = Set.of(".", ",", "(", ")");

    /** The standard comment marker, which a rule with "-" on its left side replaces. */
    public static final String STANDARD_COMMENT = "-";

    private final Map<String, List<Rule>> byFirstElement = new HashMap<>();
    private final Set<String> symbols = new LinkedHashSet<>();
    private final List<String> commentMarkers = new ArrayList<>();
    private int longest = 1;

    public static Vocabulary empty() {
        return new Vocabulary();
    }

    /** The always-on rules: other forms and tenses of EPP's own words. */
    public static Vocabulary core() {
        return CORE;
    }

    private static final Vocabulary CORE = loadCore();

    private static Vocabulary loadCore() {
        try (var in = Vocabulary.class.getResourceAsStream("/epp/dialects/forms.dialect")) {
            if (in == null) return new Vocabulary();
            return parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), "forms.dialect", true);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("could not read the built-in word forms", e);
        }
    }

    /** Is this rule element a symbol (like "{" or "==") rather than a word? */
    public static boolean isSymbol(String element) {
        return !element.matches("[a-z][a-z0-9_]*");
    }

    /**
     * A new vocabulary holding the rules of both. A rule in {@code other} wins over a clash, and comment
     * markers listed by {@code other} replace the ones listed here.
     */
    public Vocabulary plus(Vocabulary other) {
        Vocabulary merged = new Vocabulary();
        for (List<Rule> rules : byFirstElement.values()) rules.forEach(merged::add);
        for (List<Rule> rules : other.byFirstElement.values()) rules.forEach(merged::add);

        merged.commentMarkers.addAll(other.commentMarkers.isEmpty() ? commentMarkers : other.commentMarkers);
        return merged;
    }

    /**
     * @param builtIn the always-on forms may use keywords as single-word sources; dialects may not,
     *                because that would silently change what a standard EPP word means.
     */
    public static Vocabulary parse(String text, String sourceName, boolean builtIn) {
        Vocabulary vocabulary = new Vocabulary();
        String[] lines = text.split("\\r?\\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("#")) continue;

            String where = sourceName + " line " + (i + 1) + ": ";
            int equals = line.indexOf('=');

            if (equals < 0) throw new VocabularyException(where + "expected 'standard words = other way, another way'.");

            List<String> target = elements(line.substring(0, equals), where);
            if (target.isEmpty()) throw new VocabularyException(where + "nothing before the '='.");

            // "- = //" : the comment marker.
            if (target.equals(List.of(STANDARD_COMMENT))) {
                for (String alternative : line.substring(equals + 1).split(",")) {
                    List<String> marker = elements(alternative, where);
                    if (marker.isEmpty()) continue;

                    if (marker.size() != 1 || !isSymbol(marker.get(0))) {
                        throw new VocabularyException(where + "a comment marker must be a single symbol, like //.");
                    }
                    if (!vocabulary.commentMarkers.contains(marker.get(0))) vocabulary.commentMarkers.add(marker.get(0));
                }
                continue;
            }

            for (String element : target) {
                boolean standard = isSymbol(element) ? STANDARD_SYMBOLS.contains(element) : Lexer.isReservedWord(element);
                if (!standard) {
                    throw new VocabularyException(where + "'" + element + "' is not a standard EPP word or symbol, so nothing can be renamed to it.");
                }
            }

            for (String alternative : line.substring(equals + 1).split(",")) {
                List<String> from = elements(alternative, where);
                if (from.isEmpty()) continue;

                if (from.size() == 1 && !isSymbol(from.get(0)) && Lexer.isReservedWord(from.get(0)) && !builtIn) {
                    throw new VocabularyException(where + "'" + from.get(0)
                        + "' already means something in EPP, so it can't also mean '" + String.join(" ", target) + "'.");
                }
                if (from.equals(target)) continue;

                boolean skip = false;

                for (Rule existing : vocabulary.byFirstElement.getOrDefault(from.get(0), List.of())) {
                    // "a" and "an" mean the same thing now, so a dialect may use one word for both.
                    if (existing.from().equals(from) && isIndefiniteArticle(existing.to()) && isIndefiniteArticle(target)) {
                        skip = true;
                    } else if (existing.from().equals(from) && !existing.to().equals(target)) {
                        throw new VocabularyException(where + "'" + String.join(" ", from) + "' is already used for '"
                            + String.join(" ", existing.to()) + "'.");
                    }
                }

                if (!skip) vocabulary.add(new Rule(from, target));
            }
        }

        return vocabulary;
    }

    private static boolean isIndefiniteArticle(List<String> words) {
        return words.size() == 1 && (words.get(0).equals("a") || words.get(0).equals("an"));
    }

    /** Splits one side of a rule into words and symbols. */
    private static List<String> elements(String text, String where) {
        List<String> elements = new ArrayList<>();

        for (String piece : text.strip().split("\\s+")) {
            if (piece.isEmpty()) continue;

            if (piece.matches("[A-Za-z][A-Za-z0-9_]*")) {
                elements.add(piece.toLowerCase());
            } else if (piece.matches("[^A-Za-z0-9_\\s,\"']+")) {
                elements.add(piece);
            } else {
                throw new VocabularyException(where + "'" + piece + "' isn't a plain word or a symbol "
                    + "(words use letters, digits and underscores; symbols can't contain letters, digits, commas or quotes).");
            }
        }

        return elements;
    }

    private void add(Rule rule) {
        List<Rule> rules = byFirstElement.computeIfAbsent(rule.from().get(0), k -> new ArrayList<>());
        rules.removeIf(existing -> existing.from().equals(rule.from()));
        rules.add(rule);
        rules.sort((a, b) -> b.from().size() - a.from().size());   // longest phrase first
        longest = Math.max(longest, rule.from().size());

        for (String element : rule.from()) {
            if (isSymbol(element)) symbols.add(element);
        }
    }

    public boolean isEmpty() {
        return byFirstElement.isEmpty() && commentMarkers.isEmpty();
    }

    /** The longest phrase any rule matches. */
    public int longestPhrase() {
        return longest;
    }

    /** Rules whose phrase starts with this word or symbol, longest phrase first. */
    public List<Rule> rulesStartingWith(String element) {
        return byFirstElement.getOrDefault(element, List.of());
    }

    /** Every symbol a rule matches. The lexer treats these as standalone tokens, so spaces around them are optional. */
    public Set<String> symbols() {
        return symbols;
    }

    /** The comment markers a dialect asked for. Empty means the standard "-". */
    public List<String> commentMarkers() {
        return commentMarkers;
    }
}
