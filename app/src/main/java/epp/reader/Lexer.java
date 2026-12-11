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
        this.chars = code.toCharArray();
        this.sourceLines = code.split("\r?\n", -1);
    }

    public String[] getSourceLines() {
        return sourceLines;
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

    public Token[] tokenize() {
        ArrayList<Token> tokens = new ArrayList<>();

        int line = 1;
        int col = 1;
        boolean newline = false;

        for (int i = 0; i < chars.length;) {
            int startCol = col;
            char c = chars[i];

            if (Character.isWhitespace(c)) {
                if (c == '\n') {
                    newline = true;
                    line++;
                    col = 1;
                } else {
                    col++;
                }
                i++;

            } else if (c == '-' && startsLine(i)
                    && !(i + 1 < chars.length && Character.isDigit(chars[i + 1]))) {
                // A line that begins with '-' is a comment (a '-' before a digit is a negative number).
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

            } else if (c == '.') {
                tokens.add(new Token(TokenType.PERIOD, ".", line, startCol, false, newline));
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

                while (i < chars.length
                        && !Character.isWhitespace(chars[i])
                        && (chars[i] != '.'
                        || (i + 1 < chars.length && Character.isDigit(chars[i + 1])
                        && i > start && Character.isDigit(chars[i - 1])))
                        && chars[i] != '"'
                        && chars[i] != '('
                        && chars[i] != ')'
                        && chars[i] != ',') {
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

    // ----- other ways to say things -----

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
            Vocabulary.Rule rule = token.isWord ? ruleAt(tokens, i, namedWords) : null;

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
                Token made = classifyWord(word, token.line, token.col, first && token.newlineBefore);
                made.setSpan(span);
                result.add(made);
                first = false;
            }

            i += count;
        }

        return result;
    }

    // The rule matching the words starting at {@code index}, or null.
    private Vocabulary.Rule ruleAt(java.util.List<Token> tokens, int index, java.util.Set<String> namedWords) {
        Token first = tokens.get(index);

        for (Vocabulary.Rule rule : vocabulary.rulesStartingWith(first.value)) {
            int count = rule.from().size();
            if (index + count > tokens.size()) continue;

            boolean matches = true;
            for (int k = 0; k < count && matches; k++) {
                Token next = tokens.get(index + k);
                matches = next.isWord && next.value.equals(rule.from().get(k)) && next.line == first.line;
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

    // The standard word a token stands for, ignoring phrases: used to spot where a name ends.
    private String standardWord(Token token) {
        if (!token.isWord) return null;

        for (Vocabulary.Rule rule : vocabulary.rulesStartingWith(token.value)) {
            if (rule.from().size() == 1 && rule.to().size() == 1) return rule.to().get(0);
        }

        return token.value;
    }

    // Does a phrase starting here just mean "equals" or "is"? Then a name has ended.
    private boolean endsName(java.util.List<Token> tokens, int index) {
        String word = standardWord(tokens.get(index));
        if ("equals".equals(word) || "is".equals(word)) return true;

        Vocabulary.Rule rule = ruleAt(tokens, index, java.util.Set.of());
        return rule != null && rule.to().size() == 1 && (rule.to().get(0).equals("equals") || rule.to().get(0).equals("is"));
    }

    // Words that appear inside names the program introduces: after "a/an/the", "to", "use" and "for".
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

            for (int j = i + 1, taken = 0; j < tokens.size() && taken < 12; j++, taken++) {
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

    // Classifies a word as a token, considering extra keywords and standard keywords.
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
