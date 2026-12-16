package epp.lib;

import java.util.ArrayList;
import java.util.List;

import epp.errors.EppError;
import epp.token.Token;
import epp.token.TokenType;

/**
 * Reads the sentences that may open a file, in this order:
 *
 *   set dialect to pirate.
 *   cite math.
 *   cite math and dictionaries.
 *   cite math, dictionaries, and graphics.
 *   cite players as player.
 *
 * This runs on tokens, before parsing, so the libraries are known before they are needed.
 */
public final class CiteScanner {

    private CiteScanner() {}

    // One cited library, and the alias it was given ("cite players as player."), or null.
    public record Cite(Token name, Token alias) {}

    /**
     * @param cites   every library cited, in order
     * @param end     index of the first token after the opening sentences
     * @param dialect the dialect named by "set dialect to ...", or null
     */
    public record Result(List<Cite> cites, int end, Token dialect) {}

    // The dialect named by a leading "set dialect to <name>." sentence, or null if there is none.
    public static Token findDialect(Token[] tokens, String[] sourceLines) {
        if (tokens.length < 2 || tokens[0].type != TokenType.SET || !tokens[1].value.equals("dialect")) return null;

        if (tokens.length >= 5 && tokens[2].type == TokenType.TO && tokens[3].isWord && tokens[4].type == TokenType.PERIOD) {
            return tokens[3];
        }

        throw new EppError("SyntaxError", tokens[1], sourceLines,
            "A dialect sentence should look like: set dialect to pirate.",
            "Name the dialect after 'to', and end with a period.");
    }

    public static Result scan(Token[] tokens, String[] sourceLines) {
        List<Cite> cites = new ArrayList<>();
        Token dialect = findDialect(tokens, sourceLines);
        int pos = dialect == null ? 0 : 5;

        while (tokens[pos].type == TokenType.CITE) {
            pos++;

            while (true) {
                Token name = tokens[pos];

                // A library keyword (from an earlier cite) can still be the name of a library.
                if (name.type != TokenType.IDENTIFIER && name.type != TokenType.EXT) {
                    throw new EppError("GrammarError", name, sourceLines,
                        name.type == TokenType.PERIOD || name.type == TokenType.EOF
                            ? "Expected the name of a library after 'cite'."
                            : "'" + name.value + "' can't be used as a library name here.",
                        "Write something like: cite math.");
                }

                pos++;
                Token alias = null;
                Token next = tokens[pos];

                if (next.isWord && next.value.equals("as")) {
                    alias = tokens[pos + 1];

                    if (alias.type != TokenType.IDENTIFIER && alias.type != TokenType.EXT) {
                        throw new EppError("GrammarError", alias, sourceLines,
                            "Expected a short name after 'as'.",
                            "Write something like: cite " + name.value + " as " + name.value.charAt(0) + ".");
                    }

                    pos += 2;
                    next = tokens[pos];
                }

                cites.add(new Cite(name, alias));

                if (next.type == TokenType.COMMA) {
                    pos++;
                    if (tokens[pos].type == TokenType.AND) pos++;
                } else if (next.type == TokenType.AND) {
                    pos++;
                } else if (next.type == TokenType.PERIOD) {
                    pos++;
                    break;
                } else {
                    throw new EppError("PunctuationError", next.type == TokenType.EOF || next.newlineBefore
                        ? name : next, sourceLines,
                        "A 'cite' sentence needs to end with a period.",
                        "Write something like: cite math, dictionaries, and graphics.");
                }
            }
        }

        return new Result(cites, pos, dialect);
    }
}
