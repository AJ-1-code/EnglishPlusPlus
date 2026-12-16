package epp.token;

public enum TokenType {
    // Literals and names
    ARTICLE, IDENTIFIER, STRING, NUMBER, PLURAL_NUMBER, BOOLEAN,

    // Punctuation
    PERIOD, COMMA, POSSESSIVE, LPAREN, RPAREN, EOF,

    SYMBOL,   // a symbol a dialect uses (like { or ==); rewritten to a standard token before parsing

    // Libraries
    CITE, SHARE,
    EXT,    // a keyword added by a cited library

    // Assignment / output
    EQUALS, PRINT, DEBUG, WRITE, WIPE,

    // Math
    PLUS, MINUS, TIMES, OVER, POWER, MODULO, ROOT,

    // Conditions
    IF, THEN, CHECK, WHEN, DO, IS, OR, NOT, AND, LESS, GREATER, THAN, STOP, OTHERWISE,

    // Loops
    WHILE, FOR, IN, FROM, TO, BY, LEAVE, SKIP,

    // Lists and grids
    LIST, NOTHING, ADD, REMOVE, INSERT, AT, CLEAR, ITEM, LENGTH, CONTAINS, OF,
    GET, SET, GRID,

    // Error handling
    TRY, CATCH, ELSE,

    // Objects and methods
    ESSAY, ABOUT, HEADER, BODY, CLOSING, USING, USE, GIVE, BACK, IT, CLOSE,

    // Terminal I/O and utilities
    READ, LINE, WITH, TYPE,

    // Timing
    WAIT, END

}
