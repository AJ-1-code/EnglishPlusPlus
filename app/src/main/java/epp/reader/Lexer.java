package epp.reader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import epp.errors.EppError;
import epp.token.Token;
import epp.token.TokenType;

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
            {"than", "THAN"}, {"stop", "STOP"}, {"otherwise", "OTHERWISE"},
            {"true", "BOOLEAN"}, {"false", "BOOLEAN"},
            {"while", "WHILE"}, {"for", "FOR"}, {"in", "IN"}, {"from", "FROM"},
            {"to", "TO"}, {"by", "BY"}, {"leave", "LEAVE"}, {"skip", "SKIP"},
            {"list", "LIST"}, {"nothing", "NOTHING"}, {"add", "ADD"}, {"remove", "REMOVE"},
            {"insert", "INSERT"}, {"at", "AT"}, {"clear", "CLEAR"}, {"item", "ITEM"},
            {"length", "LENGTH"}, {"contains", "CONTAINS"}, {"of", "OF"},
            {"get", "GET"}, {"set", "SET"}, {"grid", "GRID"},
            {"try", "TRY"}, {"catch", "CATCH"}, {"else", "ELSE"},
            {"essay", "ESSAY"}, {"about", "ABOUT"}, {"header", "HEADER"}, {"body", "BODY"},
            {"closing", "CLOSING"}, {"using", "USING"}, {"use", "USE"}, {"give", "GIVE"},
            {"back", "BACK"}, {"it", "IT"}, {"close", "CLOSE"},
            {"read", "READ"}, {"line", "LINE"}, {"with", "WITH"}, {"type", "TYPE"},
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

    // Symbols the active dialect uses (longest first), and where comments start.
    private final java.util.List<String> symbolList;
    private final java.util.List<String> commentMarkers;

    // Lines up to this one (the "set dialect" sentence and anything above it) are read with the standard rules.
    private int preludeLine = 0;

    public Lexer(String code) {
        this(code, java.util.Set.of(), Vocabulary.core());
    }

    /**
     * @param extraKeywords words that cited libraries reserve, lexed as keyword tokens.
     * @param vocabulary    other ways to say EPP's words (other tenses, dialects), rewritten to the standard words.
     */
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

    /** Read this many lines with the standard rules, whatever the dialect (the "set dialect to ..." sentence). */
    public void setPreludeLines(int lines) {
        this.preludeLine = lines;
    }

    public static boolean isReservedWord(String word) {
        return KEYWORDS.containsKey(word);
    }

    /** True when only blanks sit between the start of the line and this position. */
    private boolean startsLine(int index) {
        for (int k = index - 1; k >= 0 && chars[k] != '\n'; k--) {
            if (chars[k] != ' ' && chars[k] != '\t' && chars[k] != '\r') return false;
        }
        return true;
    }

    /** Does a comment start at this position? */
    private boolean commentStartsAt(int index, int line) {
        if (commentMarkers.isEmpty() || line <= preludeLine) {
            return chars[index] == '-' && startsLine(index)
                && !(index + 1 < chars.length && Character.isDigit(chars[index + 1]));
        }

        for (String marker : commentMarkers) {
            if (startsWith(index, marker)) return true;
        }
        return false;
    }

    /**
     * The dialect symbol that starts at this position, or null. A '-' right before a digit is a negative
     * number, unless it follows a value (as in "x-5", which is a subtraction).
     */
    private String symbolAt(int index, int line, boolean afterValue) {
        if (symbolList.isEmpty() || line <= preludeLine) return null;

        for (String symbol : symbolList) {
            if (!startsWith(index, symbol)) continue;

            if (symbol.equals("-") && !afterValue
                    && index + 1 < chars.length && Character.isDigit(chars[index + 1])) {
                return null;
            }
            return symbol;
        }

        return null;
    }

    private boolean startsWith(int index, String text) {
        if (index + text.length() > chars.length) return false;
        for (int k = 0; k < text.length(); k++) {
            if (chars[index + k] != text.charAt(k)) return false;
        }
        return true;
    }

    /** Can an operator follow this token (so a '-' after it means subtraction)? */
    private static boolean endsValue(Token token) {
        return switch (token.type) {
            case NUMBER, PLURAL_NUMBER, STRING, RPAREN, BOOLEAN, IDENTIFIER, NOTHING, IT, EXT -> true;
            default -> false;
        };
    }

    /**
     * Reads only up to the end of the first sentence. That is all that is needed to see whether a file starts
     * with "set dialect to ...", and it means a dialect's own symbols are never read with the wrong rules.
     */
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
                // A comment runs to the end of the line. Standard EPP: a line that begins with '-'
                // (a '-' before a digit is a negative number). A dialect may choose its own marker.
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
                            case 'n' -> text.append('\n');
                            case 't' -> text.append('\t');
                            case '"' -> text.append('"');
                            case '\\' -> text.append('\\');
                            default -> text.append(ch).append(next);
                        }
                        i += 2;
                        col += 2;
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
                    throw new EppError("PunctuationError", badQuote, sourceLines,
                        "Unclosed quotation mark.",
                        "Add a closing '\"' at the end of your text.");
                }

                i++;
                col++;

                tokens.add(new Token(TokenType.STRING, text.toString(),
                    startLine, startCol, false, startNewline));

            } else if (symbol != null) {
                // A symbol the dialect uses: always a token of its own, so spaces around it are optional.
                tokens.add(new Token(TokenType.SYMBOL, symbol, line, startCol, false, newline));
                newline = false;
                i += symbol.length();
                col += symbol.length();

            } else if (c == '.') {
                tokens.add(new Token(TokenType.PERIOD, ".", line, startCol, false, newline));
                newline = false;
                i++;
                col++;

                if (firstSentenceOnly) i = chars.length;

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

                while (i < chars.length
                        && !Character.isWhitespace(chars[i])
                        && (chars[i] != '.'
                        || (i + 1 < chars.length && Character.isDigit(chars[i + 1])
                        && i > start && Character.isDigit(chars[i - 1])))
                        && chars[i] != '"'
                        && chars[i] != '('
                        && chars[i] != ')'
                        && chars[i] != ','
                        && !(i > start && symbolAt(i, line, true) != null)) {
                    i++;
                    col++;
                }

                String word = new String(chars, start, i - start);
                String lower = word.toLowerCase();

                // "dog's" becomes the word "dog" followed by a possessive marker.
                if (lower.endsWith("'s") && lower.length() > 2) {
                    String base = lower.substring(0, lower.length() - 2);
                    tokens.add(classifyWord(base, line, startCol, newline));
                    tokens.add(new Token(TokenType.POSSESSIVE, "'s", line,
                        startCol + base.length(), false, false));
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

    // other ways to say things

    /**
     * Rewrites words and phrases to standard EPP words ("set to" becomes "equals", "added" becomes "add").
     * A word the program itself uses inside a name ("a closed door equals ...") is left alone, so existing
     * programs keep working however many forms are added.
     */
    private ArrayList<Token> applyVocabulary(ArrayList<Token> tokens) {
        if (vocabulary.isEmpty()) return tokens;

        java.util.Set<String> namedWords = wordsUsedInNames(tokens);
        ArrayList<Token> result = new ArrayList<>();
        int i = 0;

        while (i < tokens.size()) {
            Token token = tokens.get(i);
            Vocabulary.Rule rule = token.isWord || token.type == TokenType.SYMBOL ? ruleAt(tokens, i, namedWords) : null;

            if (rule == null) {
                result.add(token);
                i++;
                continue;
            }

            int count = rule.from().size();
            Token last = tokens.get(i + count - 1);
            int span = last.line == token.line ? last.col + last.value.length() - token.col : token.value.length();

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

    /** The rule matching the words starting at {@code index}, or null. */
    private Vocabulary.Rule ruleAt(java.util.List<Token> tokens, int index, java.util.Set<String> namedWords) {
        Token first = tokens.get(index);

        for (Vocabulary.Rule rule : vocabulary.rulesStartingWith(first.value)) {
            int count = rule.from().size();
            if (index + count > tokens.size()) continue;

            boolean matches = true;
            for (int k = 0; k < count && matches; k++) {
                Token next = tokens.get(index + k);
                String element = rule.from().get(k);
                matches = next.value.equals(element) && next.line == first.line
                    && (Vocabulary.isSymbol(element) ? next.type == TokenType.SYMBOL : next.isWord);
            }
            if (!matches) continue;

            // Words the program uses in its own names mean what the program says.
            boolean named = false;
            for (String word : rule.from()) {
                if (!KEYWORDS.containsKey(word) && namedWords.contains(word)) named = true;
            }
            if (named) continue;

            return rule;
        }

        return null;
    }

    /** The standard word a token stands for, ignoring phrases: used to spot where a name ends. */
    private String standardWord(Token token) {
        if (!token.isWord) return null;

        for (Vocabulary.Rule rule : vocabulary.rulesStartingWith(token.value)) {
            if (rule.from().size() == 1 && rule.to().size() == 1) return rule.to().get(0);
        }

        return token.value;
    }

    /** Does a phrase starting here just mean "equals" or "is"? Then a name has ended. */
    private boolean endsName(java.util.List<Token> tokens, int index) {
        String word = standardWord(tokens.get(index));
        if ("equals".equals(word) || "is".equals(word)) return true;

        Vocabulary.Rule rule = ruleAt(tokens, index, java.util.Set.of());
        return rule != null && rule.to().size() == 1 && (rule.to().get(0).equals("equals") || rule.to().get(0).equals("is"));
    }

    /** Words that appear inside names the program introduces: after "a/an/the", "to", "use" and "for". */
    private java.util.Set<String> wordsUsedInNames(java.util.List<Token> tokens) {
        java.util.Set<String> names = new java.util.HashSet<>();

        for (int i = 0; i < tokens.size(); i++) {
            String word = standardWord(tokens.get(i));
            if (word == null) continue;

            java.util.Set<String> stops;
            switch (word) {
                case "a", "an", "the" -> stops = java.util.Set.of("equals", "is");
                case "to" -> stops = java.util.Set.of("use", "do", "then");
                case "use" -> stops = java.util.Set.of("do", "then");
                case "for" -> stops = java.util.Set.of("in", "from");
                default -> { continue; }
            }

            // "an essay about dog equals ...": what follows the article is an essay definition, not a plain name,
            // so only the essay's own name counts. (A dialect may write "essay about" as one word, like "class".)
            int first = i + 1;
            if (first < tokens.size() && (word.equals("a") || word.equals("an") || word.equals("the"))) {
                Vocabulary.Rule rule = ruleAt(tokens, first, java.util.Set.of());

                if (rule != null && rule.to().size() >= 2 && rule.to().get(0).equals("essay")) {
                    first += rule.from().size();
                } else if ("essay".equals(standardWord(tokens.get(first))) && first + 1 < tokens.size()) {
                    first += 2;   // essay about
                }
            }

            for (int j = first, taken = 0; j < tokens.size() && taken < 12; j++, taken++) {
                Token next = tokens.get(j);
                if (!next.isWord) {
                    // Parameters and loop names can be separated by commas and 'and'.
                    if (next.type == TokenType.COMMA && (word.equals("use"))) continue;
                    break;
                }

                String standard = standardWord(next);
                if (stops.contains(standard) || (stops.contains("equals") && endsName(tokens, j))) break;
                if (word.equals("use") && "and".equals(standard)) continue;

                names.add(next.value);
            }
        }

        return names;
    }

    /** The standard token for one element of a rule's right side: a word, or one of the standard symbols. */
    private Token standardToken(String element, int line, int col, boolean newline) {
        return switch (element) {
            case "." -> new Token(TokenType.PERIOD, ".", line, col, false, newline);
            case "," -> new Token(TokenType.COMMA, ",", line, col, false, newline);
            case "(" -> new Token(TokenType.LPAREN, "(", line, col, false, newline);
            case ")" -> new Token(TokenType.RPAREN, ")", line, col, false, newline);
            default -> classifyWord(element, line, col, newline);
        };
    }

    private Token classifyWord(String word, int line, int col, boolean newline) {
        if (extraKeywords.contains(word)) {
            return new Token(TokenType.EXT, word, line, col, true, newline);
        }

        TokenType keyword = KEYWORDS.get(word);

        if (keyword != null) {
            TokenType type = keyword;
            return new Token(type, word, line, col,
                type != TokenType.BOOLEAN, newline);
        }

        if (NUMBER.matcher(word).matches()) {
            return new Token(TokenType.NUMBER, word, line, col, false, newline);
        }

        if (PLURAL_NUMBER.matcher(word).matches()) {
            return new Token(TokenType.PLURAL_NUMBER,
                word.substring(0, word.length() - 1), line, col, false, newline);
        }

        if (Character.isDigit(word.charAt(0)) || (word.startsWith("-") && word.length() > 1 && Character.isDigit(word.charAt(1)))) {
            Token bad = new Token(TokenType.NUMBER, word, line, col);
            throw new EppError("SyntaxError", bad, sourceLines,
                "'" + word + "' is not a valid number or word.",
                "Names cannot start with a digit. Try 'number one' or 'list1'.");
        }

        return new Token(TokenType.IDENTIFIER, word, line, col, true, newline);
    }
}
