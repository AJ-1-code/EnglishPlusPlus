package epp.token;

public class Token {
    public final TokenType type;
    public final String value;
    public final int line;
    public final int col;
    // True for keywords and plain words (anything that could be part of a name)
    public final boolean isWord;
    //  True when a line break separated this token from the previous one.
    public final boolean newlineBefore;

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

    @Override
    public String toString() {
        return type + "(" + value + ") [" + line + ":" + col + "]";
    }
}
