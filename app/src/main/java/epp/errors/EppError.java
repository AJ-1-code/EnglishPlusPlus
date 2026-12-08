package epp.errors;

import epp.token.Token;

public class EppError extends RuntimeException {
    private final String errorType;
    private final int line;
    private final int col;
    private final int length;
    private final String sourceLine;
    private final String suggestion;

    public EppError(String errorType, Token badToken, String[] sourceLines, String message, String suggestion) {
        super(message);
        this.errorType = errorType;
        this.line = badToken.line;
        this.col = badToken.col;
        this.length = Math.max(1, badToken.value.length());
        this.sourceLine = (line >= 1 && line <= sourceLines.length) ? sourceLines[line - 1] : "";
        this.suggestion = suggestion;
    }

    public String getErrorType() {
        return errorType;
    }

    public void printReport() {
        System.err.println(errorType + " on line " + line + ": " + getMessage());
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
    }
}
