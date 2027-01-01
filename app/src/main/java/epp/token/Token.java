package epp.token;

public class Token {
    public final TokenType type;
    public final String value;
    public final int line;
    public final int col;
    public final boolean isWord;
    public final boolean newlineBefore;
    private int span = -1;

    public Token(TokenType type, String value, int line, int col, boolean isWord, boolean newlineBefore) {
        this.type = type;
        this.value = value;
        this.line = line;
        this.col = col;
        this.isWord = isWord;
        this.newlineBefore = newlineBefore;
    }

    public Token(TokenType type, String value, int line, int col) {
        this(type, value, line, col, false, false);
    }

    public int length() {
        if (span > 0) {
            return span;
        } else {
            return Math.max(1, value.length());
        }
    }

    public void setSpan(int span) {
        this.span = span;
    }

    @Override
    public String toString() {
        return type + "(" + value + ") [" + line + ":" + col + "]";
    }

    public enum TokenType {
        // every word I care about. adding one means touching like 4 files, please god no.
        ARTICLE, IDENTIFIER, STRING, NUMBER, PLURAL_NUMBER, BOOLEAN, PERIOD, COMMA, COLON, POSSESSIVE, LPAREN, RPAREN, EOF, SYMBOL, CITE, SHARE, EXT, EQUALS, PRINT, DEBUG, WRITE, WIPE, PLUS, MINUS, TIMES, OVER, POWER, MODULO, ROOT, IF, THEN, CHECK, WHEN, DO, IS, OR, NOT, AND, LESS, GREATER, THAN, STOP, DONE, ALL, AS, OTHERWISE, WHILE, FOR, IN, FROM, TO, BY, LEAVE, SKIP, NOTHING, ADD, REMOVE, INSERT, AT, CLEAR, ITEM, LENGTH, CONTAINS, OF, GET, SET, TRY, CATCH, ELSE, ESSAY, ABOUT, HEADER, BODY, CLOSING, USING, USE, GIVE, BACK, IT, CLOSE, TYPE, WAIT, END, BIT_AND, BIT_OR, BIT_XOR, BIT_NOT, SHIFT_LEFT, SHIFT_RIGHT
    }
}
