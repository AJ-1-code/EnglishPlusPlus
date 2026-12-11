package epp.reader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A table of "say it this way too" rules. Each rule rewrites a word or phrase into the standard EPP
 * words, before the parser ever sees them: "set to" means "equals", "added" means "add", and a
 * dialect like pirate says "be" for "equals".
 *
 * Rules come from small text files, one rule per line:
 *
 *     # a comment
 *     equals = equal, becomes, will be, set to
 *     give back = hand over
 *
 * The left side is standard EPP (one or more words). The right side lists the other ways to say it,
 * separated by commas, each one or more words.
 */
public final class Vocabulary {

    // Rewrite {@code from} (what the user typed) into {@code to} (standard EPP words).
    public record Rule(List<String> from, List<String> to) {}

    // A problem in a vocabulary file.
    public static final class VocabularyException extends RuntimeException {
        public VocabularyException(String message) {
            super(message);
        }
    }

    private final Map<String, List<Rule>> byFirstWord = new HashMap<>();
    private int longest = 1;

    public static Vocabulary empty() {
        return new Vocabulary();
    }

    // The always-on rules: other forms and tenses of EPP's own words.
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

    //A new vocabulary holding the rules of both. A rule in {@code other} wins over a clash.
    public Vocabulary plus(Vocabulary other) {
        Vocabulary merged = new Vocabulary();
        for (List<Rule> rules : byFirstWord.values()) rules.forEach(merged::add);
        for (List<Rule> rules : other.byFirstWord.values()) rules.forEach(merged::add);
        return merged;
    }

    
    //@param builtIn the always-on forms may use keywords as single-word sources; dialects may not,
    //because that would silently change what a standard EPP word means.
     
    public static Vocabulary parse(String text, String sourceName, boolean builtIn) {
        Vocabulary vocabulary = new Vocabulary();
        String[] lines = text.split("\\r?\\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("#")) continue;

            String where = sourceName + " line " + (i + 1) + ": ";
            int equals = line.indexOf('=');

            if (equals < 0) throw new VocabularyException(where + "expected 'standard words = other way, another way'.");

            List<String> target = words(line.substring(0, equals), where);
            if (target.isEmpty()) throw new VocabularyException(where + "nothing before the '='.");

            for (String word : target) {
                if (!Lexer.isReservedWord(word)) {
                    throw new VocabularyException(where + "'" + word + "' is not a standard EPP word, so nothing can be renamed to it.");
                }
            }

            for (String alternative : line.substring(equals + 1).split(",")) {
                List<String> from = words(alternative, where);
                if (from.isEmpty()) continue;

                if (from.size() == 1 && Lexer.isReservedWord(from.get(0)) && !builtIn) {
                    throw new VocabularyException(where + "'" + from.get(0)
                        + "' already means something in EPP, so it can't also mean '" + String.join(" ", target) + "'.");
                }
                if (from.equals(target)) continue;

                boolean skip = false;

                for (Rule existing : vocabulary.byFirstWord.getOrDefault(from.get(0), List.of())) {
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

    private static List<String> words(String text, String where) {
        List<String> words = new ArrayList<>();
        for (String word : text.strip().toLowerCase().split("\\s+")) {
            if (word.isEmpty()) continue;
            if (!word.matches("[a-z][a-z0-9_]*")) {
                throw new VocabularyException(where + "'" + word + "' isn't a plain word (letters, digits and underscores).");
            }
            words.add(word);
        }
        return words;
    }

    private void add(Rule rule) {
        List<Rule> rules = byFirstWord.computeIfAbsent(rule.from().get(0), k -> new ArrayList<>());
        rules.removeIf(existing -> existing.from().equals(rule.from()));
        rules.add(rule);
        rules.sort((a, b) -> b.from().size() - a.from().size());   // longest phrase first
        longest = Math.max(longest, rule.from().size());
    }

    public boolean isEmpty() {
        return byFirstWord.isEmpty();
    }

    // The longest phrase any rule matches.
    public int longestPhrase() {
        return longest;
    }

    // Rules whose phrase starts with this word, longest phrase first.
    public List<Rule> rulesStartingWith(String word) {
        return byFirstWord.getOrDefault(word, List.of());
    }
}
