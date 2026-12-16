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
    // How many characters this token covered in the source, when that differs from value (a rewritten word).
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

    /** How many source characters to underline for this token. */
    public int length() {
        return span > 0 ? span : Math.max(1, value.length());
    }

    public void setSpan(int span) {
        this.span = span;
    }

    @Override
    public String toString() {
        return type + "(" + value + ") [" + line + ":" + col + "]";
    }
}
