package epp.errors;

import epp.token.Token;

public class EppError extends RuntimeException {
    private final String errorType;
    private final int line;
    private final int col;
    private final int length;
    private final String sourceLine;
    private final String suggestion;
    private String sourceName;
    private final java.util.List<String> context = new java.util.ArrayList<>();

    public EppError(String errorType, Token badToken, String[] sourceLines, String message, String suggestion) {
        super(message);
        this.errorType = errorType;
        this.line = badToken.line;
        this.col = badToken.col;
        this.length = badToken.length();

        {
            if (line >= 1 && line <= sourceLines.length) {
                this.sourceLine = sourceLines[line - 1];
            } else {
                this.sourceLine = "";
            }
        }

        this.suggestion = suggestion;
    }

    public EppError inFile(String name) {
        if (sourceName == null && name != null) {
            sourceName = name;
        }

        return this;
    }

    public EppError addContext(String note) {
        context.add(note);
        return this;
    }

    public String getErrorType() {
        return errorType;
    }

    public void printReport() {
        // the nice error with the little ^ under it. my legit pride an joy of this error handdling. 
        String where;

        if (sourceName != null) {
            where = " of " + sourceName;
        } else {
            where = "";
        }

        System.err.println(errorType + " on line " + line + where + ": " + getMessage());

        if (!sourceLine.isBlank()) {
            String prefix = "  " + line + " | ";

            System.err.println(prefix + sourceLine);
            int pointerSpaces = prefix.length() + Math.max(0, col - 1);

            System.err.println(" ".repeat(pointerSpaces) + "^".repeat(length));
        }

        if (suggestion != null && !suggestion.isBlank()) {
            System.err.println("  Suggestion: " + suggestion);
        }

        for (String note : context) {
            System.err.println("  (" + note + ")");
        }
    }
}
