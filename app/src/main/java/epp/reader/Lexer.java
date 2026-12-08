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
            {"power", "POWER"}, {"root", "ROOT"}, {"modulo", "MODULO"}, {"sin", "SIN"}, {"cos", "COS"}, {"round", "ROUND"},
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

    public Lexer(String code) {
        this.chars = code.toCharArray();
        this.sourceLines = code.split("\r?\n", -1);
    }

    public String[] getSourceLines() {
        return sourceLines;
    }

    public static boolean isReservedWord(String word) {
        return KEYWORDS.containsKey(word);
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
                int startLine = line;
                int depth = 1;

                i++;
                col++;

                while (i < chars.length && depth > 0) {
                    if (chars[i] == '(') {
                        depth++;
                    } else if (chars[i] == ')') {
                        depth--;
                    }

                    if (chars[i] == '\n') {
                        line++;
                        col = 1;
                        newline = true;
                    } else {
                        col++;
                    }
                    i++;
                }

                if (depth > 0) {
                    Token badParen = new Token(TokenType.EOF, "(", startLine, startCol);
                    throw new EppError("PunctuationError", badParen, sourceLines,
                        "Unclosed parenthesis.",
                        "Add a closing ')' at the end of your comment.");
                }

            } else if (c == ')') {
                Token badParen = new Token(TokenType.EOF, ")", line, startCol);
                throw new EppError("PunctuationError", badParen, sourceLines,
                    "Unexpected closing parenthesis ')' with no matching '('.",
                    "Remove the extra ')' or add an opening '(' before your comment.");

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

        return tokens.toArray(new Token[0]);
    }

    private Token classifyWord(String word, int line, int col, boolean newline) {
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
