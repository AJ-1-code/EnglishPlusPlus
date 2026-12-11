package epp.errors;

import epp.token.Token;

public class EppError extends RuntimeException {
    private final String errorType;
    private final int line;
    private final int col;
    private final int length;
    private final String sourceLine;
    // A suggestion for how to fix the error.
    private final String suggestion;
    private String sourceName;
    private final java.util.List<String> context = new java.util.ArrayList<>();

    public EppError(String errorType, Token badToken, String[] sourceLines, String message, String suggestion) {
        super(message);
        this.errorType = errorType;
        this.line = badToken.line;
        this.col = badToken.col;
        this.length = badToken.length();
        this.sourceLine = (line >= 1 && line <= sourceLines.length) ? sourceLines[line - 1] : "";
        this.suggestion = suggestion;
    }

    // Say which file the error is in. Does nothing if that is already known (the innermost file wins).
    public EppError inFile(String name) {
        if (sourceName == null && name != null) sourceName = name;
        return this;
    }

    // Add a line of background, like which library was being loaded.
    public EppError addContext(String note) {
        context.add(note);
        return this;
    }

    public String getErrorType() {
        return errorType;
    }

    public void printReport() {
        System.err.println(errorType + " on line " + line + (sourceName != null ? " of " + sourceName : "") + ": " + getMessage());
        if (!sourceLine.isBlank()) {
            String prefix = "  " + line + " | ";
            System.err.println(prefix + sourceLine);

            // Build spaces + carets (^^^^) directly under the offending token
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
