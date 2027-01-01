package epp.reader;

import epp.errors.EppError;
import epp.token.Token.TokenType;
import epp.token.Token;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class Lexer {

    private static final Map<String, TokenType> KEYWORDS = new HashMap<>();

    static {
        String[][] table = {
            {"a", "ARTICLE"}, {"an", "ARTICLE"}, {"the", "ARTICLE"},
            {"equals", "EQUALS"}, {"print", "PRINT"}, {"debug", "DEBUG"}, {"write", "WRITE"}, {"wipe", "WIPE"},
            {"plus", "PLUS"}, {"minus", "MINUS"}, {"times", "TIMES"}, {"over", "OVER"},
            {"power", "POWER"}, {"root", "ROOT"}, {"modulo", "MODULO"}, {"cite", "CITE"}, {"share", "SHARE"}, {"check", "CHECK"}, {"when", "WHEN"},
            {"if", "IF"}, {"then", "THEN"}, {"do", "DO"}, {"is", "IS"}, {"or", "OR"},
            {"not", "NOT"}, {"and", "AND"}, {"less", "LESS"}, {"greater", "GREATER"},
            {"than", "THAN"}, {"stop", "STOP"}, {"done", "DONE"}, {"all", "ALL"}, {"as", "AS"}, {"otherwise", "OTHERWISE"},
            {"true", "BOOLEAN"}, {"false", "BOOLEAN"},
            {"while", "WHILE"}, {"for", "FOR"}, {"in", "IN"}, {"from", "FROM"},
            {"to", "TO"}, {"by", "BY"}, {"leave", "LEAVE"}, {"skip", "SKIP"},
            {"nothing", "NOTHING"}, {"add", "ADD"}, {"remove", "REMOVE"},
            {"insert", "INSERT"}, {"at", "AT"}, {"clear", "CLEAR"}, {"item", "ITEM"},
            {"length", "LENGTH"}, {"contains", "CONTAINS"}, {"of", "OF"},
            {"get", "GET"}, {"set", "SET"},
            {"try", "TRY"}, {"catch", "CATCH"}, {"else", "ELSE"},
            {"essay", "ESSAY"}, {"about", "ABOUT"}, {"header", "HEADER"}, {"body", "BODY"},
            {"closing", "CLOSING"}, {"using", "USING"}, {"use", "USE"}, {"give", "GIVE"},
            {"back", "BACK"}, {"it", "IT"}, {"close", "CLOSE"},
            {"type", "TYPE"},
            {"wait", "WAIT"}, {"end", "END"}
        };

        for (String[] row : table) {
            KEYWORDS.put(row[0], TokenType.valueOf(row[1]));
        }
    }

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern PLURAL_NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?s");
    private final char[] chars;
    private final String[] sourceLines;
    private final java.util.Set<String> extraKeywords;
    private final Vocabulary vocabulary;
    private final java.util.List<String> symbolList;
    private final java.util.List<String> commentMarkers;
    private int preludeLine = 0;

    public Lexer(String code) {
        this(code, java.util.Set.of(), Vocabulary.core());
    }

    public Lexer(String code, java.util.Set<String> extraKeywords, Vocabulary vocabulary) {
        this.extraKeywords = extraKeywords;
        this.vocabulary = vocabulary;
        this.symbolList = new ArrayList<>(vocabulary.symbols());
        this.symbolList.sort((a, b) -> b.length() - a.length());
        this.commentMarkers = vocabulary.commentMarkers();
        this.chars = code.toCharArray();
        this.sourceLines = code.split("\r?\n", -1);
    }

    public String[] getSourceLines() {
        return sourceLines;
    }

    public void setPreludeLines(int lines) {
        this.preludeLine = lines;
    }

    public static boolean isReservedWord(String word) {
        return KEYWORDS.containsKey(word);
    }

    private boolean startsLine(int index) {
        for (int k = index - 1; k >= 0 && chars[k] != '\n'; k--) {
            if (chars[k] != ' ' && chars[k] != '\t' && chars[k] != '\r') {
                return false;
            }
        }

        return true;
    }

    private boolean commentStartsAt(int index, int line) {
        // a dash at the start of a line is a comment. a dash before a number is not
        // TODO dashes should be comments before numbers sometimes. 
        if (commentMarkers.isEmpty() || line <= preludeLine) {
            return chars[index] == '-' && startsLine(index) && !(index + 1 < chars.length && Character.isDigit(chars[index + 1]));
        }

        for (String marker : commentMarkers) {
            if (startsWith(index, marker)) {
                return true;
            }
        }

        return false;
    }

    private String symbolAt(int index, int line, boolean afterValue) {
        if (symbolList.isEmpty() || line <= preludeLine) {
            return null;
        }

        for (String symbol : symbolList) {
            if (!startsWith(index, symbol)) {
                continue;
            }

            if (symbol.equals("-") && !afterValue && index + 1 < chars.length && Character.isDigit(chars[index + 1])) {
                return null;
            }

            return symbol;
        }

        return null;
    }

    private boolean startsWith(int index, String text) {
        if (index + text.length() > chars.length) {
            return false;
        }

        for (int k = 0; k < text.length(); k++) {
            if (chars[index + k] != text.charAt(k)) {
                return false;
            }
        }

        return true;
    }

    private static boolean endsValue(Token token) {
        switch (token.type) {
            case NUMBER:

            case PLURAL_NUMBER:

            case STRING:

            case RPAREN:

            case BOOLEAN:

            case IDENTIFIER:

            case NOTHING:

            case IT:

            case EXT: {
                return true;
            }

            default: {
                return false;
            }
        }
    }

    public Token[] tokenizeFirstSentence() {
        return lex(true);
    }

    public Token[] tokenize() {
        return lex(false);
    }

    private Token[] lex(boolean firstSentenceOnly) {
        ArrayList<Token> tokens = new ArrayList<>();
        int line = 1;
        int col = 1;
        boolean newline = false;

        for (int i = 0; i < chars.length;) {
            int startCol = col;
            char c = chars[i];
            String symbol = symbolAt(i, line, !tokens.isEmpty() && endsValue(tokens.get(tokens.size() - 1)));

            if (Character.isWhitespace(c)) {
                if (c == '\n') {
                    newline = true;
                    line++;
                    col = 1;
                } else {
                    col++;
                }

                i++;
            } else if (commentStartsAt(i, line)) {
                while (i < chars.length && chars[i] != '\n') {
                    i++;
                    col++;
                }
            } else if (c == '"') {
                int startLine = line;
                boolean startNewline = newline;

                newline = false;
                StringBuilder text = new StringBuilder();

                i++;
                col++;
                boolean closed = false;

                while (i < chars.length) {
                    char ch = chars[i];

                    if (ch == '"') {
                        closed = true;
                        break;
                    }

                    if (ch == '\\' && i + 1 < chars.length) {
                        char next = chars[i + 1];

                        switch (next) {
                            case 'n': {
                                text.append('\n');
                                i += 2;
                                col += 2;
                                break;
                            }

                            case 't': {
                                text.append('\t');
                                i += 2;
                                col += 2;
                                break;
                            }

                            case '"': {
                                text.append('"');
                                i += 2;
                                col += 2;
                                break;
                            }

                            case '\\': {
                                text.append('\\');
                                i += 2;
                                col += 2;
                                break;
                            }

                            case 'u': {
                                if (i + 5 < chars.length) {
                                    String hex = new String(chars, i + 2, 4);

                                    try {
                                        text.append((char) Integer.parseInt(hex, 16));
                                        i += 6;
                                        col += 6;
                                    } catch (NumberFormatException e) {
                                        text.append(ch).append(next);
                                        i += 2;
                                        col += 2;
                                    }
                                } else {
                                    text.append(ch).append(next);
                                    i += 2;
                                    col += 2;
                                }

                                break;
                            }

                            default: {
                                text.append(ch).append(next);
                                i += 2;
                                col += 2;
                                break;
                            }
                        }

                        continue;
                    }

                    if (ch == '\n') {
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }

                    text.append(ch);
                    i++;
                }

                if (!closed) {
                    Token badQuote = new Token(TokenType.STRING, "\"", startLine, startCol);

                    throw new EppError("PunctuationError", badQuote, sourceLines, "Unclosed quotation mark.", "Add a closing '\"' at the end of your text.");
                }

                i++;
                col++;
                tokens.add(new Token(TokenType.STRING, text.toString(), startLine, startCol, false, startNewline));
            } else if (symbol != null) {
                tokens.add(new Token(TokenType.SYMBOL, symbol, line, startCol, false, newline));
                newline = false;
                i += symbol.length();
                col += symbol.length();
            } else if (c == '.') {
                tokens.add(new Token(TokenType.PERIOD, ".", line, startCol, false, newline));
                newline = false;
                i++;
                col++;

                if (firstSentenceOnly) {
                    i = chars.length;
                }
            } else if (c == ':') {
                // colon is new TODO whitespace for some code?
                tokens.add(new Token(TokenType.COLON, ":", line, startCol, false, newline));
                newline = false;
                i++;
                col++;
            } else if (c == ',') {
                tokens.add(new Token(TokenType.COMMA, ",", line, startCol, false, newline));
                newline = false;
                i++;
                col++;
            } else if (c == '(') {
                tokens.add(new Token(TokenType.LPAREN, "(", line, startCol, false, newline));
                newline = false;
                i++;
                col++;
            } else if (c == ')') {
                tokens.add(new Token(TokenType.RPAREN, ")", line, startCol, false, newline));
                newline = false;
                i++;
                col++;
            } else {
                int start = i;

                while (i < chars.length && !Character.isWhitespace(chars[i]) && (chars[i] != '.' || (i + 1 < chars.length && Character.isDigit(chars[i + 1]) && i > start && Character.isDigit(chars[i - 1]))) && chars[i] != '"' && chars[i] != '(' && chars[i] != ')' && chars[i] != ',' && chars[i] != ':' && !(i > start && symbolAt(i, line, true) != null)) {
                    i++;
                    col++;
                }

                String word = new String(chars, start, i - start);
                String lower = word.toLowerCase();

                if (lower.endsWith("'s") && lower.length() > 2) {
                    String base = lower.substring(0, lower.length() - 2);

                    tokens.add(classifyWord(base, line, startCol, newline));
                    tokens.add(new Token(TokenType.POSSESSIVE, "'s", line, startCol + base.length(), false, false));
                } else {
                    tokens.add(classifyWord(lower, line, startCol, newline));
                }

                newline = false;
            }
        }

        tokens.add(new Token(TokenType.EOF, "", line, col, false, newline));
        tokens = applyVocabulary(tokens);

        return tokens.toArray(new Token[0]);
    }

    private ArrayList<Token> applyVocabulary(ArrayList<Token> tokens) {
        if (vocabulary.isEmpty()) {
            return tokens;
        }

        java.util.Set<String> namedWords = wordsUsedInNames(tokens);
        ArrayList<Token> result = new ArrayList<>();
        int i = 0;

        while (i < tokens.size()) {
            Token token = tokens.get(i);
            Vocabulary.Rule rule;

            if (token.isWord || token.type == TokenType.SYMBOL) {
                rule = ruleAt(tokens, i, namedWords);
            } else {
                rule = null;
            }

            if (rule == null) {
                result.add(token);
                i++;
                continue;
            }

            int count = rule.from().size();
            Token last = tokens.get(i + count - 1);
            int span;

            if (last.line == token.line) {
                span = last.col + last.value.length() - token.col;
            } else {
                span = token.value.length();
            }

            boolean first = true;

            for (String word : rule.to()) {
                Token made = standardToken(word, token.line, token.col, first && token.newlineBefore);

                made.setSpan(span);
                result.add(made);
                first = false;
            }

            i += count;
        }

        return result;
    }

    private Vocabulary.Rule ruleAt(java.util.List<Token> tokens, int index, java.util.Set<String> namedWords) {
        Token first = tokens.get(index);

        for (Vocabulary.Rule rule : vocabulary.rulesStartingWith(first.value)) {
            int count = rule.from().size();

            if (index + count > tokens.size()) {
                continue;
            }

            boolean matches = true;

            for (int k = 0; k < count && matches; k++) {
                Token next = tokens.get(index + k);
                String element = rule.from().get(k);
                boolean rightKind;

                if (Vocabulary.isSymbol(element)) {
                    rightKind = next.type == TokenType.SYMBOL;
                } else {
                    rightKind = next.isWord;
                }

                matches = next.value.equals(element) && next.line == first.line && rightKind;
            }

            if (!matches) {
                continue;
            }

            boolean named = false;

            for (String word : rule.from()) {
                if (!KEYWORDS.containsKey(word) && namedWords.contains(word)) {
                    named = true;
                }
            }

            if (named) {
                continue;
            }

            return rule;
        }

        return null;
    }

    private String standardWord(Token token) {
        if (!token.isWord) {
            return null;
        }

        for (Vocabulary.Rule rule : vocabulary.rulesStartingWith(token.value)) {
            if (rule.from().size() == 1 && rule.to().size() == 1) {
                return rule.to().get(0);
            }
        }

        return token.value;
    }

    private boolean endsName(java.util.List<Token> tokens, int index) {
        String word = standardWord(tokens.get(index));

        if ("equals".equals(word) || "is".equals(word)) {
            return true;
        }

        Vocabulary.Rule rule = ruleAt(tokens, index, java.util.Set.of());

        return rule != null && rule.to().size() == 1 && (rule.to().get(0).equals("equals") || rule.to().get(0).equals("is"));
    }

    private java.util.Set<String> wordsUsedInNames(java.util.List<Token> tokens) {
        java.util.Set<String> names = new java.util.HashSet<>();

        for (int i = 0; i < tokens.size(); i++) {
            String word = standardWord(tokens.get(i));

            if (word == null) {
                continue;
            }

            java.util.Set<String> stops;

            switch (word) {
                case "a":

                case "an":

                case "the": {
                    stops = java.util.Set.of("equals", "is");
                    break;
                }

                case "to": {
                    stops = java.util.Set.of("use", "do", "then");
                    break;
                }

                case "use": {
                    stops = java.util.Set.of("do", "then");
                    break;
                }

                case "for": {
                    stops = java.util.Set.of("in", "from");
                    break;
                }

                default: {
                    continue;
                }
            }

            int first = i + 1;

            if (first < tokens.size() && (word.equals("a") || word.equals("an") || word.equals("the"))) {
                Vocabulary.Rule rule = ruleAt(tokens, first, java.util.Set.of());

                if (rule != null && rule.to().size() >= 2 && rule.to().get(0).equals("essay")) {
                    first += rule.from().size();
                } else if ("essay".equals(standardWord(tokens.get(first))) && first + 1 < tokens.size()) {
                    first += 2;
                }
            }

            for (int j = first, taken = 0; j < tokens.size() && taken < 12; j++, taken++) {
                Token next = tokens.get(j);

                if (!next.isWord) {
                    if (next.type == TokenType.COMMA && (word.equals("use"))) {
                        continue;
                    }

                    break;
                }

                String standard = standardWord(next);

                if (stops.contains(standard) || (stops.contains("equals") && endsName(tokens, j))) {
                    break;
                }

                if (word.equals("use") && "and".equals(standard)) {
                    continue;
                }

                names.add(next.value);
            }
        }

        return names;
    }

    private Token standardToken(String element, int line, int col, boolean newline) {
        switch (element) {
            case ".": {
                return new Token(TokenType.PERIOD, ".", line, col, false, newline);
            }

            case ",": {
                return new Token(TokenType.COMMA, ",", line, col, false, newline);
            }

            case "(": {
                return new Token(TokenType.LPAREN, "(", line, col, false, newline);
            }

            case ")": {
                return new Token(TokenType.RPAREN, ")", line, col, false, newline);
            }

            default: {
                return classifyWord(element, line, col, newline);
            }
        }
    }

    private Token classifyWord(String word, int line, int col, boolean newline) {
        if (extraKeywords.contains(word)) {
            return new Token(TokenType.EXT, word, line, col, true, newline);
        }

        TokenType keyword = KEYWORDS.get(word);

        if (keyword != null) {
            TokenType type = keyword;

            return new Token(type, word, line, col, type != TokenType.BOOLEAN, newline);
        }

        if (NUMBER.matcher(word).matches()) {
            return new Token(TokenType.NUMBER, word, line, col, false, newline);
        }

        if (PLURAL_NUMBER.matcher(word).matches()) {
            return new Token(TokenType.PLURAL_NUMBER, word.substring(0, word.length() - 1), line, col, false, newline);
        }

        if (Character.isDigit(word.charAt(0)) || (word.startsWith("-") && word.length() > 1 && Character.isDigit(word.charAt(1)))) {
            Token bad = new Token(TokenType.NUMBER, word, line, col);

            throw new EppError("SyntaxError", bad, sourceLines, "'" + word + "' is not a valid number or word.", "Names cannot start with a digit. Try 'number one' or 'list1'.");
        }

        return new Token(TokenType.IDENTIFIER, word, line, col, true, newline);
    }

    public static final class Vocabulary {
        private static final java.util.Set<String> LIBRARY_WORDS = java.util.Set.of("list", "grid", "array", "read", "line", "number", "with");

        public static final class Rule {
            private final List<String> from;
            private final List<String> to;

            public Rule(List<String> from, List<String> to) {
                this.from = from;
                this.to = to;
            }

            public List<String> from() {
                return from;
            }

            public List<String> to() {
                return to;
            }
        }

        public static final class VocabularyException extends RuntimeException {
            public VocabularyException(String message) {
                super(message);
            }
        }

        private static final Set<String> STANDARD_SYMBOLS = Set.of(".", ",", "(", ")");
        public static final String STANDARD_COMMENT = "-";
        private final Map<String, List<Rule>> byFirstElement = new HashMap<>();
        private final Set<String> symbols = new LinkedHashSet<>();
        private final List<String> commentMarkers = new ArrayList<>();
        private int longest = 1;

        public static Vocabulary empty() {
            return new Vocabulary();
        }

        public static Vocabulary core() {
            return CORE;
        }

        private static final Vocabulary CORE = loadCore();

        // TODO more dialects. shakespeare??

        private static Vocabulary loadCore() {
            try (java.io.InputStream in = Vocabulary.class.getResourceAsStream("/epp/dialects/forms.dialect")) {
                if (in == null) {
                    return new Vocabulary();
                }

                return parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), "forms.dialect", true);
            } catch (java.io.IOException e) {
                throw new IllegalStateException("could not read the built-in word forms", e);
            }
        }

        public static boolean isSymbol(String element) {
            return !element.matches("[a-z][a-z0-9_]*");
        }

        public Vocabulary plus(Vocabulary other) {
            Vocabulary merged = new Vocabulary();

            for (List<Rule> rules : byFirstElement.values()) {
                rules.forEach(merged::add);
            }

            for (List<Rule> rules : other.byFirstElement.values()) {
                rules.forEach(merged::add);
            }

            List<String> markers2;

            if (other.commentMarkers.isEmpty()) {
                markers2 = commentMarkers;
            } else {
                markers2 = other.commentMarkers;
            }

            merged.commentMarkers.addAll(markers2);

            return merged;
        }

        public static Vocabulary parse(String text, String sourceName, boolean builtIn) {
            Vocabulary vocabulary = new Vocabulary();
            String[] lines = text.split("\\r?\\n");

            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].strip();

                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                String where = sourceName + " line " + (i + 1) + ": ";
                int equals = line.indexOf('=');

                if (equals < 0) {
                    throw new VocabularyException(where + "expected 'standard words = other way, another way'.");
                }

                List<String> target = elements(line.substring(0, equals), where);

                if (target.isEmpty()) {
                    throw new VocabularyException(where + "nothing before the '='.");
                }

                if (target.equals(List.of(STANDARD_COMMENT))) {
                    for (String alternative : line.substring(equals + 1).split(",")) {
                        List<String> marker = elements(alternative, where);

                        if (marker.isEmpty()) {
                            continue;
                        }

                        if (marker.size() != 1 || !isSymbol(marker.get(0))) {
                            throw new VocabularyException(where + "a comment marker must be a single symbol, like //.");
                        }

                        if (!vocabulary.commentMarkers.contains(marker.get(0))) {
                            vocabulary.commentMarkers.add(marker.get(0));
                        }
                    }

                    continue;
                }

                for (String element : target) {
                    boolean standard;

                    if (isSymbol(element)) {
                        standard = STANDARD_SYMBOLS.contains(element);
                    } else {
                        standard = Lexer.isReservedWord(element) || LIBRARY_WORDS.contains(element);
                    }

                    if (!standard) {
                        throw new VocabularyException(where + "'" + element + "' is not a standard EPP word or symbol, so nothing can be renamed to it.");
                    }
                }

                for (String alternative : line.substring(equals + 1).split(",")) {
                    List<String> from = elements(alternative, where);

                    if (from.isEmpty()) {
                        continue;
                    }

                    if (from.size() == 1 && !isSymbol(from.get(0)) && Lexer.isReservedWord(from.get(0)) && !builtIn) {
                        throw new VocabularyException(where + "'" + from.get(0) + "' already means something in EPP, so it can't also mean '" + String.join(" ", target) + "'.");
                    }

                    if (from.equals(target)) {
                        continue;
                    }

                    boolean skip = false;

                    for (Rule existing : vocabulary.byFirstElement.getOrDefault(from.get(0), List.of())) {
                        if (existing.from().equals(from) && isIndefiniteArticle(existing.to()) && isIndefiniteArticle(target)) {
                            skip = true;
                        } else if (existing.from().equals(from) && !existing.to().equals(target)) {
                            throw new VocabularyException(where + "'" + String.join(" ", from) + "' is already used for '" + String.join(" ", existing.to()) + "'.");
                        }
                    }

                    if (!skip) {
                        vocabulary.add(new Rule(from, target));
                    }
                }
            }

            return vocabulary;
        }

        private static boolean isIndefiniteArticle(List<String> words) {
            return words.size() == 1 && (words.get(0).equals("a") || words.get(0).equals("an"));
        }

        private static List<String> elements(String text, String where) {
            List<String> elements = new ArrayList<>();

            for (String piece : text.strip().split("\\s+")) {
                if (piece.isEmpty()) {
                    continue;
                }

                if (piece.matches("[A-Za-z][A-Za-z0-9_]*")) {
                    elements.add(piece.toLowerCase());
                } else if (piece.matches("[^A-Za-z0-9_\\s,\"']+")) {
                    elements.add(piece);
                } else {
                    throw new VocabularyException(where + "'" + piece + "' isn't a plain word or a symbol " + "(words use letters, digits and underscores; symbols can't contain letters, digits, commas or quotes).");
                }
            }

            return elements;
        }

        private void add(Rule rule) {
            List<Rule> rules = byFirstElement.computeIfAbsent(rule.from().get(0), k -> new ArrayList<>());

            rules.removeIf(existing -> existing.from().equals(rule.from()));
            rules.add(rule);
            rules.sort((a, b) -> b.from().size() - a.from().size());
            longest = Math.max(longest, rule.from().size());

            for (String element : rule.from()) {
                if (isSymbol(element)) {
                    symbols.add(element);
                }
            }
        }

        public boolean isEmpty() {
            return byFirstElement.isEmpty() && commentMarkers.isEmpty();
        }

        public int longestPhrase() {
            return longest;
        }

        public List<Rule> rulesStartingWith(String element) {
            return byFirstElement.getOrDefault(element, List.of());
        }

        public Set<String> symbols() {
            return symbols;
        }

        public List<String> commentMarkers() {
            return commentMarkers;
        }
    }
}
