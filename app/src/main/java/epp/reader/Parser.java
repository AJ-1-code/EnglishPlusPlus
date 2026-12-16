package epp.reader;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

import epp.ast.Expr;
import epp.lib.CiteScanner;
import epp.lib.ExtStmt;
import epp.lib.ParserApi;
import epp.lib.FunctionRef;
import epp.lib.Syntax;
import epp.ast.Expr.CompareOp;
import epp.ast.Stmt;
import epp.ast.Stmt.ListOpKind;
import epp.errors.EppError;
import epp.token.Token;
import epp.token.TokenType;
import epp.value.EppValue;

/**
 * Turns tokens into an AST.
 *
 * Names are only ever introduced after an article ('a', 'an', 'the'). Because a name may
 * be several words long ("my dog", "power test"), the parser remembers every name that has
 * been introduced and resolves a run of words to the longest known name.
 */
public class Parser {

    private final Token[] tokens;
    private final String[] sourceLines;
    private int pos = 0;

    private final ArrayDeque<Set<String>> nameScopes = new ArrayDeque<>();
    private final Set<String> classNames = new HashSet<>();

    private int loopDepth = 0;
    private int methodDepth = 0;
    private boolean groupedExpressionEndedStatement = false;
    private boolean parsingGridDimensions = false;

    private final Syntax syntax;
    private final ParserApi api = new Api();
    private final String moduleName;

    // What this file defines, for functions to be called and for "share".
    private final Map<String, FunctionRef> functions = new LinkedHashMap<>();
    private final Set<String> topLevelClasses = new LinkedHashSet<>();
    private final Set<String> topLevelConstants = new LinkedHashSet<>();
    private record Shared(Token at, String name) {}
    private final List<Shared> sharedNames = new ArrayList<>();
    private final Set<String> sharedFunctions = new LinkedHashSet<>();
    private final Set<String> sharedClasses = new LinkedHashSet<>();
    private final Set<String> sharedConstants = new LinkedHashSet<>();

    public Parser(Token[] tokens, String[] sourceLines, Syntax syntax, String moduleName) {
        this.moduleName = moduleName;
        this.tokens = tokens;
        this.sourceLines = sourceLines;
        this.syntax = syntax;
        nameScopes.push(new HashSet<>());
    }

    public Stmt.Block parseProgram() {
        Token start = peek();
        List<Stmt> statements = new ArrayList<>();

        // Cite sentences were already handled before parsing (see Frontend); skip past them.
        pos = CiteScanner.scan(tokens, sourceLines).end();
        start = peek();

        // What cited EPP libraries share is already known by name.
        for (String name : syntax.importedConstants()) declareName(name);
        classNames.addAll(syntax.importedClasses());

        prescanFunctions();

        while (!check(TokenType.EOF)) {
            Stmt statement = parseTopLevelStatement();
            statements.add(statement);

            if (statement instanceof Stmt.Declare d && d.constant()) topLevelConstants.add(d.name());
            if (statement instanceof Stmt.ClassDef c) topLevelClasses.add(c.name());
        }

        resolveShares();

        return new Stmt.Block(start, statements, false);
    }

    /** Functions this file defines, by name. */
    public Map<String, FunctionRef> functions() { return functions; }

    public Set<String> sharedFunctions() { return sharedFunctions; }

    public Set<String> sharedClasses() { return sharedClasses; }

    public Set<String> sharedConstants() { return sharedConstants; }

    /** Only the top level of a file may define functions or share things. */
    private Stmt parseTopLevelStatement() {
        if (check(TokenType.TO)) return parseFunctionDefinition();
        if (check(TokenType.SHARE)) return parseShare();
        return parseStatement();
    }

    /**
     * Finds every top-level "to name use inputs do" before parsing, so a function can be called
     * before the place where it is defined. Only the name and the number of inputs matter here.
     */
    private void prescanFunctions() {
        int depth = 0;

        for (int i = pos; i < tokens.length; i++) {
            Token token = tokens[i];

            if (token.type == TokenType.DO) {
                depth++;
            } else if (token.type == TokenType.STOP) {
                depth = Math.max(0, depth - 1);
            } else if (token.type == TokenType.TO && depth == 0 && (i == pos || tokens[i - 1].type == TokenType.PERIOD || tokens[i - 1].type == TokenType.STOP)) {
                int j = i + 1;
                List<String> words = new ArrayList<>();

                while (j < tokens.length && tokens[j].type == TokenType.IDENTIFIER) {
                    words.add(tokens[j].value);
                    j++;
                }

                if (words.isEmpty()) continue;

                int arity = 0;

                if (tokens[j].type == TokenType.USE) {
                    arity = 1;
                    j++;

                    while (j < tokens.length && tokens[j].type != TokenType.DO
                            && tokens[j].type != TokenType.THEN && tokens[j].type != TokenType.EOF) {
                        if (tokens[j].type == TokenType.COMMA) {
                            arity++;
                            if (tokens[j + 1].type == TokenType.AND) j++;
                        } else if (tokens[j].type == TokenType.AND) {
                            arity++;
                        }
                        j++;
                    }
                }

                String name = String.join(" ", words);
                functions.putIfAbsent(name, FunctionRef.forEpp(name, arity));
            }
        }
    }

    private Stmt parseFunctionDefinition() {
        Token to = peek();
        Stmt.MethodDef definition = parseMethod();

        FunctionRef function = functions.get(definition.name());

        if (function == null || function.arity() != definition.params().size()) {
            throw new IllegalStateException("function '" + definition.name() + "' was not found by the pre-scan");
        }

        if (function.definition() != null) {
            throw new EppError("GrammarError", definition.at(), sourceLines,
                "The function '" + definition.name() + "' is defined twice.",
                "Give each function a different name.");
        }

        Syntax.Binding clash = syntax.lookup(definition.name());
        if (clash != null) {
            throw new EppError("GrammarError", definition.at(), sourceLines,
                "'" + definition.name() + "' is already provided by the '" + clash.library() + "' library.",
                "Pick a different name for this function.");
        }

        function.setDefinition(definition);
        return new Stmt.FunctionDef(to, function);
    }

    /** share create player and describe player. */
    private Stmt parseShare() {
        Token share = advance();
        List<String> names = new ArrayList<>();

        while (true) {
            List<Token> words = readWords(
                "GrammarError",
                "Expected the name of something to share after 'share'.",
                "Write: share create player and describe player.",
                TokenType.COMMA, TokenType.AND);

            String name = joinWords(words);
            names.add(name);
            sharedNames.add(new Shared(words.get(0), name));

            if (check(TokenType.COMMA)) {
                advance();
                if (check(TokenType.AND)) advance();
            } else if (check(TokenType.AND)) {
                advance();
            } else {
                break;
            }
        }

        expectPeriod();
        return new Stmt.Share(share, names);
    }

    /** Checks that everything named in a 'share' sentence exists, and sorts it by kind. */
    private void resolveShares() {
        for (Shared shared : sharedNames) {
            String name = shared.name();

            if (functions.containsKey(name)) {
                sharedFunctions.add(name);
            } else if (topLevelClasses.contains(name)) {
                sharedClasses.add(name);
            } else if (topLevelConstants.contains(name)) {
                sharedConstants.add(name);
            } else {
                throw new EppError("ReferenceError", shared.at(), sourceLines,
                    "'" + name + "' can't be shared, because this file doesn't define a function, essay or 'the' constant with that name.",
                    isKnownName(name)
                        ? "Only functions, essays and constants declared with 'the' can be shared, not variables."
                        : "Check the spelling, or define it somewhere in this file.");
            }
        }
    }

    private Stmt parseStatement() {
        Token first = peek();

        if (matchKnownName() != null || first.type == TokenType.IT) {
            return parseNameStatement();
        }

        switch (first.type) {
            case ARTICLE: return parseDeclaration();
            case PRINT: return parsePrint();
            case DEBUG: return parseDebug();
            case WRITE: return parseWrite();
            case WIPE: return parseWipe();
            case IF: return parseIf();
            case CHECK: return parseCheck();
            case WHEN:
                throw new EppError("SyntaxError", first, sourceLines,
                    "'when' only belongs inside a 'check ... do ... stop' block.",
                    "Write: check x do when 1 then ... otherwise ... stop.");
            case WHILE: return parseWhile();
            case FOR: return parseFor();
            case LEAVE: return parseLeave();
            case SKIP: return parseSkip();
            case GIVE: return parseGiveBack();
            case TRY: return parseTry();
            case CLOSE: return parseClose();
            case DO: return parseBlock(true, true);
            case IDENTIFIER:
                if (atQualifier() || matchLibraryWord() != null) {
                    Expr call = parseExpression();
                    expectStatementPeriod();
                    return new Stmt.ExprStmt(first, call);
                }
                throw unknownVariable(first);
            case EXT: {
                Syntax.Hook<epp.lib.StatementParser> hook = syntax.statement(first.value);

                if (hook == null) {
                    throw new EppError("SyntaxError", first, sourceLines,
                        "'" + first.value + "' can't start a sentence here.",
                        syntax.verb(first.value) != null
                            ? "'" + first.value + "' goes after something, like: my thing " + first.value + " ..."
                            : "Check how the library that provides '" + first.value + "' expects it to be used.");
                }

                advance();
                ExtStmt node = hook.parser().parse(api);
                expectStatementPeriod();
                return new Stmt.Ext(first, first.value, node);
            }
            case CITE:
                throw new EppError("SyntaxError", first, sourceLines,
                    "'cite' sentences must come first in your file.",
                    "Move this 'cite' to the top, before any other sentence.");
            case SHARE:
                throw new EppError("SyntaxError", first, sourceLines,
                    "'share' can only be used at the top level of a file.",
                    "Move this 'share' out of any 'do ... stop' block.");
            case TO:
                throw new EppError("SyntaxError", first, sourceLines,
                    "A function can only be defined at the top level of a file.",
                    "Move this 'to ... do ... stop' out of any other 'do ... stop' block.");
            case STOP:
                throw new EppError("SyntaxError", first, sourceLines,
                    "Found 'stop' but there is no open 'do' block to close.",
                    "Remove this 'stop' or add the 'do' it belongs to.");
            case OTHERWISE:
                throw new EppError("SyntaxError", first, sourceLines,
                    "'otherwise' needs an 'if' before it.",
                    "Write: if x is 1 then ... otherwise ...");
            case WAIT: return parseWait();
            case END: return parseEnd();
            case ELSE:
            case CATCH:
                throw new EppError("SyntaxError", first, sourceLines,
                    "'" + first.value + "' has no matching 'if' or 'try' before it.",
                    "Place it directly after the block it belongs to.");
            default:
                throw new EppError("SyntaxError", first, sourceLines,
                    "You cannot start a sentence with '" + first.value + "'.",
                    "Start with 'a', 'an', 'the', 'print', 'if', 'while', 'for', 'try', or an existing name.");
        }
    }

    private EppError unknownVariable(Token name) {
        List<String> libraries = syntax.librariesProviding(name.value);

        if (!libraries.isEmpty()) {
            return new EppError("ReferenceError", name, sourceLines,
                "Unknown variable '" + name.value + "'.",
                "'" + name.value + "' comes from the '" + libraries.get(0) + "' library. Add 'cite "
                    + libraries.get(0) + ".' at the top of your file.");
        }

        return new EppError("ReferenceError", name, sourceLines,
            "Unknown variable '" + name.value + "'.",
            "Introduce it first, like: a " + name.value + " equals ...");
    }

    private Stmt parseDeclaration() {
        Token article = advance();

        if (check(TokenType.ESSAY) && peekAt(1).type == TokenType.ABOUT) {
            return parseClassDefinition(article);
        }

        List<Token> words = readWords(
            "GrammarError",
            "Expected a variable name after '" + article.value + "'.",
            "Write something like: " + article.value + " number one equals 1.",
            TokenType.EQUALS, TokenType.IS);

        String key = joinWords(words);
        requireNotReserved(words, key);

        expectEquals("Expected 'equals' after '" + key + "'.",
            "Assign a value using 'equals' (or 'is', 'set to', 'becomes').");

        //System.out.println("START DECLARATION: " + peek().value);

        Expr init = parseValueMaybeConditional();

        //System.out.println("FINISHED INITIALIZER: " + key + " | next token: " + peek().value);

        expectStatementPeriod();

        //System.out.println("ABOUT TO DECLARE: " + key);
        declareName(key);

        return new Stmt.Declare(words.get(0), key, article.value.equals("the"), init);
    }

    private Stmt parseNameStatement() {
        Expr target = parsePrimaryChain(true);
        Token next = peek();

        switch (next.type) {
            case IS:
            case EQUALS: {
                advance();
                Expr value = parseValueMaybeConditional();
                expectStatementPeriod();

                if (target instanceof Expr.Variable v) {
                    return new Stmt.Assign(v.at(), v.name(), value);
                }

                if (target instanceof Expr.Field f) {
                    return new Stmt.FieldAssign(f.at(), f.object(), f.name(), value);
                }

                throw new EppError("SyntaxError", next, sourceLines,
                    "You can only update a variable or an object's field this way.",
                    "Write: <name> equals <value>.  or  <object>'s <field> equals <value>.");
            }

            case ADD:
            case REMOVE:
            case INSERT:
            case CLEAR:
            case SET:
                return parseListOperation(target);

            case EXT: {
                Syntax.Hook<epp.lib.VerbParser> hook = syntax.verb(next.value);

                if (hook == null) {
                    throw new EppError("SyntaxError", next, sourceLines,
                        "'" + next.value + "' can't follow '" + describe(target) + "' here.",
                        "Check how the library that provides '" + next.value + "' expects it to be used.");
                }

                advance();
                ExtStmt node = hook.parser().parse(target, api);
                expectStatementPeriod();
                return new Stmt.Ext(next, next.value, node);
            }

            case PERIOD:
                if (target instanceof Expr.MethodCall) {
                    advance();
                    return new Stmt.ExprStmt(target.at(), target);
                }

            default:
                throw new EppError("SyntaxError", next, sourceLines,
                    "I don't know what to do with '" + describe(target) + "' on its own.",
                    "Update it with 'equals', change a list with 'add'/'remove'/'set', or call a method with 'using'.");
        }
    }

    private String describe(Expr e) {
        if (e instanceof Expr.Variable v) return v.name();
        if (e instanceof Expr.Field f) return f.name();
        return "this";
    }

    /** value, or: value if condition else it equals other */
    private Expr parseValueMaybeConditional() {
        Expr value = parseExpression();

        if (check(TokenType.IF)) {
            Token ifToken = advance();
            Expr condition = parseCondition();

            if (!check(TokenType.ELSE)) {
                throw new EppError("GrammarError", peek(), sourceLines,
                    "A conditional assignment needs an 'else' part.",
                    "Write: a number equals 1 if <condition> else it equals 0.");
            }
            advance();

            expect(TokenType.IT, "SyntaxError",
                "Expected 'it' after 'else' in a conditional assignment.",
                "Write: ... else it equals 0.");
            expectEquals("Expected 'equals' after 'it'.",
                "Write: ... else it equals 0.");

            Expr other = parseExpression();

            return new Expr.Conditional(ifToken, condition, value, other);
        }

        return value;
    }

    private void requireNotReserved(List<Token> words, String key) {
        if (words.size() == 1 && words.get(0).type != TokenType.IDENTIFIER) {
            throw new EppError("GrammarError", words.get(0), sourceLines,
                "'" + key + "' is a reserved word, so it can't be a name by itself.",
                "Use two or more words, like 'my " + key + "'.");
        }
    }

    private Stmt parsePrint() {
        Token print = advance();
        Expr value = parseExpression();

        if (groupedExpressionEndedStatement) {
            groupedExpressionEndedStatement = false;
        } else {
            expectStatementPeriod();
        }

        return new Stmt.Print(print, value);
    }

    private Stmt parseWrite() {
        Token write = advance();
        Expr value = parseExpression();

        if (groupedExpressionEndedStatement) {
            groupedExpressionEndedStatement = false;
        } else {
            expectStatementPeriod();
        }

        return new Stmt.Write(write, value);
    }

    private Stmt parseWipe() {
        Token keyword = advance();
        expectStatementPeriod();
        return new Stmt.Wipe(keyword, null);
    }

    private static void enableAnsi() {
        try {
            new ProcessBuilder("cmd", "/c", "").inheritIO().start().waitFor();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private Stmt parseDebug() {
        Token debug = advance();
        Expr value = parseExpression();
        expectStatementPeriod();
        return new Stmt.Debug(debug, value);
    }

    private Stmt parseClose() {
        Token close = advance();
        Expr target = parseExpression();
        expectStatementPeriod();
        return new Stmt.Close(close, target);
    }

    private Stmt parseWait() {
        Token wait = advance();
        Expr time = parseExpression();
        expectStatementPeriod();
        return new Stmt.Wait(wait, time);
    }

    private Stmt parseEnd() {
        Token end = advance();
        expectStatementPeriod();
        return new Stmt.End(end, null);
    }

    private Stmt parseListOperation(Expr target) {
        Token op = advance();

        switch (op.type) {
            case ADD: {
                Expr value = parseExpression();
                expectPeriod();
                return new Stmt.ListOp(op, target, ListOpKind.ADD, value, null, null);
            }

            case REMOVE: {
                if (check(TokenType.ITEM)) {
                    advance();
                    Expr index = parseExpression();
                    expectPeriod();
                    return new Stmt.ListOp(op, target, ListOpKind.REMOVE_AT, index, null, null);
                }

                Expr value = parseExpression();
                expectPeriod();
                return new Stmt.ListOp(op, target, ListOpKind.REMOVE_VALUE, value, null, null);
            }

            case INSERT: {
                Expr value = parseExpression();
                expect(TokenType.AT, "SyntaxError",
                    "Expected 'at' after the value being inserted.",
                    "Write: my list insert 99 at 1.");
                Expr index = parseExpression();
                expectPeriod();
                return new Stmt.ListOp(op, target, ListOpKind.INSERT, value, index, null);
            }

            case CLEAR: {
                expectPeriod();
                return new Stmt.ListOp(op, target, ListOpKind.CLEAR, null, null, null);
            }

            default: {
                // thing set at using 1, 0, 1 to value.
                if (check(TokenType.AT)) {
                    advance();
                    expect(TokenType.USING, "SyntaxError",
                        "Expected 'using' after 'set at'.",
                        "Write: arr set at using 1, 0, 1 to 5.");
                    List<Expr> indices = parseItems();

                    expect(TokenType.TO, "SyntaxError",
                        "Expected 'to' before the new value.",
                        "Write: arr set at using 1, 0, 1 to 5.");

                    Expr value = parseExpression();
                    expectPeriod();
                    return new Stmt.IndexSet(op, target, indices, value);
                }

                Expr first = parseOperand();
                Expr second = null;

                if (check(TokenType.BY)) {
                    advance();
                    second = parseOperand();
                }

                expect(TokenType.TO, "SyntaxError",
                    "Expected 'to' before the new value.",
                    "Write: my list set 0 to 5.  or  my grid set 0 by 1 to 5.");

                Expr value = parseExpression();
                expectPeriod();

                if (second == null) {
                    return new Stmt.ListOp(op, target, ListOpKind.SET, first, value, null);
                }

                return new Stmt.ListOp(op, target, ListOpKind.SET_CELL, first, second, value);
            }
        }
    }

    private Stmt parseIf() {
        Token ifToken = advance();
        List<Stmt.Branch> branches = new ArrayList<>();

        Expr condition = parseCondition();
        branches.add(new Stmt.Branch(condition, parseBody(ifToken, "if")));

        while ((check(TokenType.OR) || check(TokenType.ELSE)) && peekAt(1).type == TokenType.IF) {
            advance();
            Token elif = advance();
            Expr elifCondition = parseCondition();
            branches.add(new Stmt.Branch(elifCondition, parseBody(elif, "or if")));
        }

        Stmt otherwise = null;

        // "else" means "otherwise" after an if.
        if (check(TokenType.OTHERWISE) || check(TokenType.ELSE)) {
            Token otherwiseToken = advance();

            otherwise = parseBodyOrSentence(otherwiseToken, "otherwise");
        }

        return new Stmt.If(ifToken, branches, otherwise);
    }

    /** check x do when 1 then ... when 2, 3, or 4 do ... stop otherwise ... stop. */
    private Stmt parseCheck() {
        Token checkToken = advance();
        Expr subject = parseExpression();

        expect(TokenType.DO, "SyntaxError",
            "Expected 'do' after what you are checking.",
            "Write: check x do when 1 then ... otherwise ... stop.");

        List<Stmt.Case> cases = new ArrayList<>();
        Stmt otherwise = null;

        while (true) {
            if (check(TokenType.WHEN)) {
                Token when = advance();

                if (otherwise != null) {
                    throw new EppError("SyntaxError", when, sourceLines,
                        "'when' can't come after 'otherwise'.",
                        "Put 'otherwise' last, just before 'stop'");
                }

                List<Expr> values = new ArrayList<>();
                values.add(parseExpression());

                while (check(TokenType.COMMA) || check(TokenType.OR)) {
                    if (check(TokenType.COMMA)) {
                        advance();
                        if (check(TokenType.OR)) advance();
                    } else {
                        advance();
                    }
                    values.add(parseExpression());
                }

                cases.add(new Stmt.Case(values, parseBody(when, "when")));

            } else if (check(TokenType.OTHERWISE)) {
                Token otherwiseToken = advance();

                if (otherwise != null) {
                    throw new EppError("SyntaxError", otherwiseToken, sourceLines,
                        "A 'check' can only have one 'otherwise'.",
                        "Remove the extra 'otherwise'.");
                }

                otherwise = parseBodyOrSentence(otherwiseToken, "otherwise");

            } else if (check(TokenType.STOP)) {
                advance();
                acceptOptionalPeriod();
                break;

            } else {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", checkToken, sourceLines,
                        "This 'check' is never closed.",
                        "Finish it with 'stop'");
                }

                throw new EppError("SyntaxError", peek(), sourceLines,
                    "Expected 'when', 'otherwise', or 'stop' inside this 'check', but found '" + peek().value + "'.",
                    "Each case starts with 'when'; finish the check with 'stop'");
            }
        }

        if (cases.isEmpty()) {
            throw new EppError("SyntaxError", checkToken, sourceLines,
                "This 'check' has no 'when' cases.",
                "Write: check x do when 1 then ... otherwise ... stop.");
        }

        return new Stmt.Check(checkToken, subject, cases, otherwise);
    }

    private Stmt parseWhile() {
        Token whileToken = advance();
        Expr condition = parseCondition();

        loopDepth++;
        Stmt body = parseBody(whileToken, "while");
        loopDepth--;

        return new Stmt.While(whileToken, condition, body);
    }

    private Stmt parseFor() {
        Token forToken = advance();

        List<Token> words = readWords(
            "GrammarError",
            "Expected a loop variable name after 'for'.",
            "Write: for i in my list do ...  or  for i from 1 to 10 do ...",
            TokenType.IN, TokenType.FROM);

        String variable = joinWords(words);
        requireNotReserved(words, variable);

        if (check(TokenType.IN)) {
            advance();
            Expr iterable = parseExpression();

            Stmt body = parseLoopBody(forToken, variable);

            return new Stmt.ForEach(forToken, variable, iterable, body);
        }

        if (check(TokenType.FROM)) {
            advance();
            Expr from = parseExpression();

            expect(TokenType.TO, "SyntaxError",
                "Expected 'to' in a counting loop.",
                "Write: for i from 1 to 10 do ...");

            Expr to = parseExpression();
            Expr step = null;

            if (check(TokenType.BY)) {
                advance();
                step = parseExpression();
            }

            Stmt body = parseLoopBody(forToken, variable);

            return new Stmt.ForRange(forToken, variable, from, to, step, body);
        }

        throw new EppError("SyntaxError", peek(), sourceLines,
            "Expected 'in' or 'from' after the loop variable '" + variable + "'.",
            "Write: for i in my list do ...  or  for i from 1 to 10 do ...");
    }

    private Stmt parseLoopBody(Token forToken, String variable) {
        nameScopes.push(new HashSet<>());
        declareName(variable);
        loopDepth++;

        try {
            return parseBody(forToken, "for");
        } finally {
            loopDepth--;
            nameScopes.pop();
        }
    }

    private Stmt parseLeave() {
        Token leave = advance();
        expectStatementPeriod();

        if (loopDepth == 0) {
            throw new EppError("SyntaxError", leave, sourceLines,
                "You tried to 'leave.', but you aren't inside a loop!",
                "Only use 'leave.' inside a 'while' or 'for' loop.");
        }

        return new Stmt.Leave(leave);
    }

    private Stmt parseSkip() {
        Token skip = advance();
        expectStatementPeriod();

        if (loopDepth == 0) {
            throw new EppError("SyntaxError", skip, sourceLines,
                "You tried to 'skip.', but you aren't inside a loop!",
                "Only use 'skip.' inside a 'while' or 'for' loop.");
        }

        return new Stmt.Skip(skip);
    }

    private Stmt parseGiveBack() {
        Token give = advance();

        expect(TokenType.BACK, "SyntaxError",
            "Expected 'back' after 'give'.",
            "Write: give back 5.  or just: give back.");

        if (methodDepth == 0) {
            throw new EppError("SyntaxError", give, sourceLines,
                "'give back' only makes sense inside a method.",
                "Define a method with 'to <name> use <inputs> do ... stop' inside an essay's body.");
        }

        Expr value = null;

        if (!check(TokenType.PERIOD)) {
            value = parseExpression();
        }

        expectStatementPeriod();

        return new Stmt.GiveBack(give, value);
    }

    private Stmt parseTry() {
        Token tryToken = advance();
        Stmt body = parseBodyOrSentence(tryToken, "try");

        Stmt catchBody = null;
        String catchVariable = null;
        Stmt elseBody = null;

        if (check(TokenType.CATCH)) {
            Token catchToken = advance();

            nameScopes.push(new HashSet<>());
            try {
                if (check(TokenType.ARTICLE)) {
                    advance();
                    List<Token> words = readWords(
                        "GrammarError",
                        "Expected a name for the error after 'catch'.",
                        "Write: catch the problem do ...",
                        TokenType.DO, TokenType.THEN);
                    catchVariable = joinWords(words);
                    requireNotReserved(words, catchVariable);
                    declareName(catchVariable);
                }

                catchBody = parseBodyOrSentence(catchToken, "catch");
            } finally {
                nameScopes.pop();
            }
        }

        if (check(TokenType.ELSE)) {
            Token elseToken = advance();
            elseBody = parseBodyOrSentence(elseToken, "else");
        }

        return new Stmt.Try(tryToken, body, catchBody, catchVariable, elseBody);
    }

    /** do ... stop  When ownScope is false, names stay visible to the caller (essay headers). */
    private Stmt.Block parseBlock(boolean ownScope, boolean runtimeScope) {
        Token doToken = expect(TokenType.DO, "SyntaxError",
            "Expected 'do' to open a block.",
            "Write 'do' and close the block with 'stop'");

        if (ownScope) nameScopes.push(new HashSet<>());

        List<Stmt> statements = new ArrayList<>();

        try {
            while (!check(TokenType.STOP)) {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", doToken, sourceLines,
                        "Unclosed 'do' block: I never found its 'stop'.",
                        "Add 'stop' to close your 'do' block.");
                }

                statements.add(parseStatement());
            }

            advance();
            acceptOptionalPeriod();
        } finally {
            if (ownScope) nameScopes.pop();
        }

        return new Stmt.Block(doToken, statements, runtimeScope);
    }

    /** Like parseBody, but a bare sentence is also accepted (try, catch, else). */
    private Stmt parseBodyOrSentence(Token owner, String what) {
        if (check(TokenType.DO) || check(TokenType.THEN)) {
            return parseBody(owner, what);
        }

        return parseStatement();
    }

    private Stmt parseBody(Token owner, String what) {
        if (check(TokenType.DO)) {
            return parseBlock(true, true);
        }

        if (check(TokenType.THEN)) {
            advance();
            return parseStatement();
        }

        throw new EppError("SyntaxError", peek(), sourceLines,
            "Expected 'then' or 'do' after your '" + what + "' part.",
            "Add 'then' (one sentence) or 'do ... stop' (several sentences).");
    }

    private Stmt parseClassDefinition(Token article) {
        Token essay = advance();
        advance();


        List<Token> words = readWords(
            "GrammarError",
            "Expected a name after 'essay about'.",
            "Write: an essay about dog equals header do ... stop body do ... stop closing do ... stop",
            TokenType.EQUALS, TokenType.IS);

        String name = joinWords(words);

        expectEquals(
            "Expected 'equals' after 'essay about " + name + "'.",
            "Write: an essay about " + name + " equals header do ... stop body do ... stop closing do ... stop");

        classNames.add(name);

        int savedLoop = loopDepth;
        int savedMethod = methodDepth;
        loopDepth = 0;
        methodDepth = 0;

        nameScopes.push(new HashSet<>());

        try {
            expect(TokenType.HEADER, "SyntaxError",
                "An essay must begin with 'header do'.",
                "Write: header do ... stop");
            Stmt.Block header = parseBlock(false, false);

            expect(TokenType.BODY, "SyntaxError",
                "Expected 'body do' after the header.",
                "Write: body do ... stop");
            Token bodyDo = expect(TokenType.DO, "SyntaxError",
                "Expected 'do' after 'body'.",
                "Write: body do ... stop");

            List<Stmt.MethodDef> methods = new ArrayList<>();

            while (!check(TokenType.STOP)) {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", bodyDo, sourceLines,
                        "Unclosed 'body do' block: I never found its 'stop'.",
                        "Add 'stop' to close the body.");
                }

                if (!check(TokenType.TO)) {
                    throw new EppError("SyntaxError", peek(), sourceLines,
                        "Inside 'body do' you can only define methods.",
                        "Write: to bark use size do ... stop");
                }

                methods.add(parseMethod());
            }

            advance();
            acceptOptionalPeriod();

            expect(TokenType.CLOSING, "SyntaxError",
                "Expected 'closing do' after the body.",
                "Write: closing do ... stop");
            Stmt.Block closing = parseBlock(true, true);

            return new Stmt.ClassDef(essay, name, header, methods, closing);
        } finally {
            nameScopes.pop();
            loopDepth = savedLoop;
            methodDepth = savedMethod;
        }
    }

    private Stmt.MethodDef parseMethod() {
        Token to = advance();

        List<Token> nameWords = new ArrayList<>();
        while (peek().isWord
                && peek().type != TokenType.USE
                && peek().type != TokenType.DO
                && peek().type != TokenType.THEN) {
            Token word = advance();

            if (word.type != TokenType.IDENTIFIER) {
                throw new EppError("GrammarError", word, sourceLines,
                    "'" + word.value + "' is a reserved word and can't be part of a method name.",
                    "Pick a different word for this method.");
            }

            nameWords.add(word);
        }

        if (nameWords.isEmpty()) {
            throw new EppError("GrammarError", peek(), sourceLines,
                "Expected a method name after 'to'.",
                "Write: to bark use size do ... stop");
        }

        String name = joinWords(nameWords);
        List<String> params = new ArrayList<>();

        nameScopes.push(new HashSet<>());
        int savedLoop = loopDepth;
        loopDepth = 0;
        methodDepth++;

        try {
            if (check(TokenType.USE)) {
                advance();

                while (true) {
                    List<Token> words = readWords(
                        "GrammarError",
                        "Expected an input name after 'use'.",
                        "Write: to bark use size do ...  or  to move use dx and dy do ...",
                        TokenType.COMMA, TokenType.AND, TokenType.DO, TokenType.THEN);

                    String param = joinWords(words);
                    requireNotReserved(words, param);
                    params.add(param);
                    declareName(param);

                    if (check(TokenType.COMMA)) {
                        advance();
                        if (check(TokenType.AND)) advance();
                    } else if (check(TokenType.AND)) {
                        advance();
                    } else {
                        break;
                    }
                }
            }

            Stmt body = parseBody(to, "method");

            return new Stmt.MethodDef(to, name, params, body);
        } finally {
            methodDepth--;
            loopDepth = savedLoop;
            nameScopes.pop();
        }
    }

    private static final class ClauseState {
        Expr subject = null;
        CompareOp op = CompareOp.EQ;
        boolean negated = false;
    }

    private Expr parseCondition() {
        ClauseState state = new ClauseState();

        List<Expr> clauses = new ArrayList<>();
        List<Token> joins = new ArrayList<>();

        boolean sawComma = false;
        Token finalConnector = null;

        clauses.add(parseClause(state));

        while (true) {
            if (check(TokenType.COMMA)) {
                Token comma = advance();
                sawComma = true;

                if (check(TokenType.AND) || check(TokenType.OR)) {
                    finalConnector = advance();
                    joins.add(finalConnector);

                    if (check(TokenType.THEN) || check(TokenType.DO)
                            || check(TokenType.PERIOD) || check(TokenType.ELSE)) {
                        throw new EppError("SyntaxError", comma, sourceLines,
                            "Expected one final condition after '" + finalConnector.value + "'.",
                            "Write something like: if x is 1, 2, or 3 do ...");
                    }
                } else {
                    joins.add(null);
                }

            } else if (check(TokenType.AND) || check(TokenType.OR)) {
                Token connector = advance();

                if (sawComma) finalConnector = connector;

                joins.add(connector);

            } else {
                break;
            }

            clauses.add(parseClause(state));
        }

        Expr result = clauses.get(0);

        for (int i = 1; i < clauses.size(); i++) {
            Token connector = sawComma
                ? (finalConnector != null ? finalConnector : syntheticOr(clauses.get(0)))
                : joins.get(i - 1);

            boolean isAnd = connector.type == TokenType.AND;
            result = new Expr.Logic(connector, isAnd, result, clauses.get(i));
        }

        return result;
    }

    private Token syntheticOr(Expr near) {
        Token at = near.at();
        return new Token(TokenType.OR, "or", at.line, at.col);
    }

    /** Looking at "(": does it hold a condition (it compares or joins things) rather than arithmetic? */
    private boolean parenthesesHoldCondition() {
        int depth = 0;

        for (int i = 0; pos + i < tokens.length; i++) {
            TokenType type = peekAt(i).type;

            if (type == TokenType.LPAREN) {
                depth++;
            } else if (type == TokenType.RPAREN) {
                depth--;
                if (depth == 0) return false;
            } else if (type == TokenType.EOF || type == TokenType.PERIOD) {
                return false;
            } else if (type == TokenType.IS || type == TokenType.EQUALS || type == TokenType.GREATER
                    || type == TokenType.LESS || type == TokenType.AND || type == TokenType.OR
                    || type == TokenType.NOT) {
                return true;
            }
        }

        return false;
    }

    private Expr parseClause(ClauseState state) {
        //System.out.println("CONDITION: " + peek().value + " | distance known: " + isKnownName("distance") + " | scopes: " + nameScopes);
        Token first = peek();
        
        if (first.type == TokenType.NOT) {
            advance();
            return new Expr.Not(first, parseClause(state));
        }

        // A whole condition in parentheses: "(x is 1 or y is 2) and z is 3", "not (x is 3)".
        // Parentheses around plain arithmetic, like "(x plus 1) is 5", are handled as part of the expression.
        if (first.type == TokenType.LPAREN && parenthesesHoldCondition()) {
            advance();
            Expr inner = parseCondition();

            if (!check(TokenType.RPAREN)) {
                throw new EppError("PunctuationError", first, sourceLines,
                    "This '(' is never closed.",
                    "Add a ')' after the condition, like: (x is 1 or y is 2).");
            }

            advance();
            return inner;
        }

        // "x is greater than 3 and less than 5", "x < 5 or is 5": the subject is carried over.
        if (state.subject != null
                && (first.type == TokenType.GREATER || first.type == TokenType.LESS
                    || first.type == TokenType.IS || first.type == TokenType.EQUALS)) {
            return parseComparison(state.subject, state, first);
        }

        Expr expression = parseExpression();

        // "is" is optional before "greater than" and "less than": "x less than 5".
        if (check(TokenType.IS) || check(TokenType.EQUALS)
                || check(TokenType.GREATER) || check(TokenType.LESS)) {
            return parseComparison(expression, state, peek());
        }

        // "x is not 3 and 4": the bare value repeats the comparison, including "not".
        if (state.subject != null) {
            return new Expr.Compare(first, state.subject, state.op, expression, state.negated, true);
        }

        return expression;
    }

    private Expr parseComparison(Expr subject, ClauseState state, Token opToken) {
        boolean negated = false;
        CompareOp op = CompareOp.EQ;

        if (check(TokenType.IS)) {
            advance();

            if (check(TokenType.NOT)) {
                advance();
                negated = true;
            }
        } else if (check(TokenType.EQUALS)) {
            advance();
        }

        if (check(TokenType.GREATER)) {
            advance();
            expect(TokenType.THAN, "GrammarError",
                "Expected 'than' after 'greater'.", "Write 'is greater than'.");
            op = CompareOp.GT;

            if (check(TokenType.OR) && peekAt(1).type == TokenType.EQUALS) {
                advance();
                advance();
                op = CompareOp.GE;
            }
        } else if (check(TokenType.LESS)) {
            advance();
            expect(TokenType.THAN, "GrammarError",
                "Expected 'than' after 'less'.", "Write 'is less than'.");
            op = CompareOp.LT;

            if (check(TokenType.OR) && peekAt(1).type == TokenType.EQUALS) {
                advance();
                advance();
                op = CompareOp.LE;
            }
        } else if (check(TokenType.EQUALS)) {
            advance();
        }

        Expr target = parseExpression();

        state.subject = subject;
        state.op = op;
        state.negated = negated;

        return new Expr.Compare(opToken, subject, op, target, negated, false);
    }

    private Expr parseExpression() {
        Expr left = parseOperand();

        while (isMathOperator(peek().type)) {
            Token op = advance();
            Expr right = parseOperand();
            left = new Expr.Binary(op, left, right);
        }

        return left;
    }

    private boolean isMathOperator(TokenType type) {
        return type == TokenType.PLUS
            || type == TokenType.MINUS
            || type == TokenType.TIMES
            || type == TokenType.OVER
            || type == TokenType.POWER
            || type == TokenType.ROOT
            || type == TokenType.MODULO;
    }

    private Expr parseOperand() {
        Token token = peek();

        if (!parsingGridDimensions && looksLikeGridLiteral()) {
            return parseGridLiteral();
        }

        if (!parsingGridDimensions && looksLikeArrayLiteral()) {
            return parseArrayLiteral();
        }

        if (matchKnownName() != null || token.type == TokenType.IT) {
            return parsePrimaryChain(false);
        }

        switch (token.type) {
            case STRING:
                advance();
                return new Expr.Literal(token, EppValue.string(token.value));

            case NUMBER:
                advance();
                return new Expr.Literal(token, EppValue.number(Double.parseDouble(token.value)));

            case BOOLEAN:
                advance();
                return new Expr.Literal(token, EppValue.bool(token.value.equals("true")));

            case NOTHING:
                advance();
                return new Expr.Literal(token, EppValue.NOTHING);

            case LIST: {
                advance();
                expect(TokenType.OF, "SyntaxError",
                    "Expected 'of' after 'list'.", "Write: list of 1, 2, and 3.");

                if (check(TokenType.NOTHING)) {
                    advance();
                    return new Expr.ListLiteral(token, new ArrayList<>());
                }

                return new Expr.ListLiteral(token, parseItems());
            }

            case ITEM: {
                advance();
                Expr index = parseOperand();
                expect(TokenType.OF, "SyntaxError",
                    "Expected 'of' after the item index.", "Write: item 0 of my list.");
                Expr target = parseOperand();
                return new Expr.ItemOf(token, index, target);
            }

            case LENGTH: {
                advance();
                expect(TokenType.OF, "SyntaxError",
                    "Expected 'of' after 'length'.", "Write: length of my list.");
                return new Expr.LengthOf(token, parseOperand());
            }

            case TYPE: {
                advance();
                expect(TokenType.OF, "SyntaxError",
                    "Expected 'of' after 'type'.", "Write: type of my value.");
                return new Expr.TypeOf(token, parseOperand());
            }

            case ESSAY:
                return parseNewObject();

            case READ:
                return parseRead();

            case DO: {
                // A grouped expression: do <expression> stop   (an older "do 1 plus 2. stop." also works)
                Token doToken = advance();
                Expr expression = parseExpression();

                if (check(TokenType.PERIOD)) advance();

                if (!check(TokenType.STOP)) {
                    throw new EppError("SyntaxError", check(TokenType.EOF) || peek().newlineBefore ? doToken : peek(), sourceLines,
                        "This grouped expression is never closed with 'stop'.",
                        "Write: do 1 plus 2 stop");
                }

                advance();

                // Older programs wrote "stop." even in the middle of a sentence. A period that is followed
                // by something no sentence can start with belongs to the group, not to the statement.
                if (check(TokenType.PERIOD) && continuesSentence(peekAt(1).type)) advance();

                return expression;
            }

            case LPAREN: {
                Token open = advance();
                Expr inner = parseExpression();

                if (!check(TokenType.RPAREN)) {
                    throw new EppError("PunctuationError", open, sourceLines,
                        "This '(' is never closed.",
                        "Add a ')' after the grouped expression, like: (1 plus 2) times 3.");
                }

                advance();
                return inner;
            }

            case IDENTIFIER: {
                if (atQualifier()) return parseQualified();
                LibMatch library = matchLibraryWord();
                if (library != null) return parseLibraryUse(library);
                throw unknownVariable(token);
            }

            default:
                throw new EppError("SyntaxError", token, sourceLines,
                    "Expected a value or variable, but found '" + token.value + "'.",
                    "Provide a string, number, boolean, list, or existing variable name.");
        }
    }

    private boolean looksLikeGridLiteral() {
        boolean sawBy = false;
        int doDepth = 0;

        for (int i = pos; i < tokens.length; i++) {
            TokenType type = tokens[i].type;

            if (type == TokenType.DO) {
                doDepth++;
            } else if (type == TokenType.STOP) {
                doDepth--;
            }

            if (doDepth == 0) {
                if (type == TokenType.PERIOD || type == TokenType.EOF) {
                    return false;
                }

                if (type == TokenType.BY) {
                    sawBy = true;
                }

                if (type == TokenType.GRID) {
                    return sawBy;
                }
            }
        }

        return false;
    }

    /**
     * Is this "2 by 3 by 3 array"? The dimensions are numbers or names joined by 'by' (or simple math),
     * followed by the word 'array'. 'array' is an ordinary word, so a variable can still be called that.
     */
    private boolean looksLikeArrayLiteral() {
        boolean sawBy = false;
        boolean startsWithNumber = peek().type == TokenType.NUMBER;

        for (int i = 0; pos + i < tokens.length; i++) {
            Token token = peekAt(i);

            if (token.type == TokenType.IDENTIFIER && token.value.equals("array")) {
                return i > 0 && (sawBy || startsWithNumber);
            }

            switch (token.type) {
                case BY -> sawBy = true;
                case NUMBER, IDENTIFIER, PLUS, MINUS, TIMES, OVER, POWER, ROOT, MODULO, LPAREN, RPAREN -> { }
                default -> { return false; }
            }
        }

        return false;
    }

    /** 2 by 3 by 3 array, 2 by 2 array of 1, 2, 3, and 4, or 3 by 3 by 3 array of 0s. */
    private Expr parseArrayLiteral() {
        Token arrayAt = peek();
        List<Expr> dims = new ArrayList<>();

        boolean previous = parsingGridDimensions;
        parsingGridDimensions = true;

        try {
            dims.add(parseExpression());

            while (check(TokenType.BY)) {
                advance();
                dims.add(parseExpression());
            }

            if (!(check(TokenType.IDENTIFIER) && peek().value.equals("array"))) {
                throw new EppError("SyntaxError", peek(), sourceLines,
                    "Expected 'array' after the dimensions.",
                    "Write: an arr equals 2 by 3 by 3 array.");
            }
            advance();
        } finally {
            parsingGridDimensions = previous;
        }

        if (check(TokenType.OF)) {
            advance();

            if (check(TokenType.PLURAL_NUMBER)) {
                Token fill = advance();
                return new Expr.ArrayLiteral(arrayAt, dims, null,
                    new Expr.Literal(fill, EppValue.number(Double.parseDouble(fill.value))));
            }

            return new Expr.ArrayLiteral(arrayAt, dims, parseItems(), null);
        }

        return new Expr.ArrayLiteral(arrayAt, dims, null, null);
    }

    private Expr parseGridLiteral() {
        Token gridAt = peek();

        Expr rows;
        Expr cols;

        boolean previous = parsingGridDimensions;
        parsingGridDimensions = true;

        try {
            rows = parseExpression();

            expect(TokenType.BY, "SyntaxError",
                "Expected 'by' between the grid dimensions.",
                "Write: a grid equals 20 by 40 grid.");

            cols = parseExpression();

            expect(TokenType.GRID, "SyntaxError",
                "Expected 'grid' after the dimensions.",
                "Write: a grid equals 20 by 40 grid.");
        } finally {
            parsingGridDimensions = previous;
        }

        if (check(TokenType.OF)) {
            advance();

            if (check(TokenType.PLURAL_NUMBER)) {
                Token fill = advance();

                return new Expr.GridLiteral(gridAt, rows, cols, null,
                    new Expr.Literal(fill, EppValue.number(Double.parseDouble(fill.value))));
            }

            return new Expr.GridLiteral(gridAt, rows, cols, parseItems(), null);
        }

        return new Expr.GridLiteral(gridAt, rows, cols, null, null);
    }

    private Expr parseNewObject() {
        Token essay = advance();

        expect(TokenType.ABOUT, "SyntaxError",
            "Expected 'about' after 'essay'.", "Write: essay about dog using nothing.");

        String className = null;
        int length = 0;

        for (int count = 1; peekAt(count - 1).isWord && count <= 12; count++) {
            StringBuilder candidate = new StringBuilder();

            for (int i = 0; i < count; i++) {
                if (i > 0) candidate.append(' ');
                candidate.append(peekAt(i).value);
            }

            if (classNames.contains(candidate.toString())) {
                className = candidate.toString();
                length = count;
            }
        }

        if (className == null) {
            throw new EppError("ReferenceError", peek(), sourceLines,
                "I don't know an essay about '" + peek().value + "'.",
                "Define it first with: an essay about " + peek().value + " equals header do ...");
        }

        for (int i = 0; i < length; i++) advance();

        List<Expr> args = check(TokenType.USING) ? parseArguments() : new ArrayList<>();

        return new Expr.NewObject(essay, className, args);
    }

    private Expr parseRead() {
        Token read = advance();
        String kind;

        if (check(TokenType.LINE)) {
            advance();
            kind = "line";
        } else if (peek().type == TokenType.IDENTIFIER && peek().value.equals("number")) {
            advance();
            kind = "number";
        } else {
            throw new EppError("SyntaxError", peek(), sourceLines,
                "Expected 'line' or 'number' after 'read'.",
                "Write: a name equals read line.  or  a age equals read number.");
        }

        Expr prompt = null;

        if (check(TokenType.WITH)) {
            advance();
            prompt = parseOperand();
        }

        return new Expr.ReadInput(read, kind, prompt);
    }

    /** A name (or 'it') followed by 's fields, method calls, get and contains. */
    private Expr parsePrimaryChain(boolean statementMode) {
        Expr expression;
        NameMatch match = matchKnownName();

        if (match != null) {
            Token start = peek();
            for (int i = 0; i < match.count; i++) advance();
            expression = new Expr.Variable(start, match.key);
        } else if (check(TokenType.IT)) {
            expression = new Expr.SelfRef(advance());
        } else {
            throw new EppError("SyntaxError", peek(), sourceLines,
                "Expected a name here.", "Introduce it first with 'a' or 'the'.");
        }

        while (true) {
            Token next = peek();

            if (next.type == TokenType.POSSESSIVE) {
                advance();
                expression = new Expr.Field(next, expression, readFieldName());

            } else if (next.type == TokenType.IDENTIFIER && !(parsingGridDimensions && next.value.equals("array"))) {
                List<Token> words = new ArrayList<>();
                while (check(TokenType.IDENTIFIER)) {
                    words.add(advance());
                }

                List<Expr> args = check(TokenType.USING) ? parseArguments() : new ArrayList<>();
                expression = new Expr.MethodCall(words.get(0), expression, joinWords(words), args);

            } else if (!statementMode && next.type == TokenType.GET && peekAt(1).type == TokenType.AT) {
                // thing get at using 1, 0, 1
                advance();
                advance();
                expect(TokenType.USING, "SyntaxError",
                    "Expected 'using' after 'get at'.",
                    "Write: arr get at using 1, 0, 1.");
                expression = new Expr.GetAt(next, expression, parseItems());

            } else if (!statementMode && next.type == TokenType.GET) {
                advance();
                Expr index = parseOperand();
                Expr col = null;

                if (check(TokenType.BY)) {
                    advance();
                    col = parseOperand();
                }

                expression = new Expr.Get(next, expression, index, col);

            } else if (!statementMode && next.type == TokenType.CONTAINS) {
                advance();
                return new Expr.Contains(next, expression, parseOperand());

            } else {
                return expression;
            }
        }
    }

    private String readFieldName() {
        if (!peek().isWord) {
            throw new EppError("SyntaxError", peek(), sourceLines,
                "Expected a field name after \"'s\".",
                "Write: my dog's x");
        }

        List<Token> words = new ArrayList<>();
        words.add(advance());

        while (check(TokenType.IDENTIFIER)) {
            words.add(advance());
        }

        return joinWords(words);
    }

    private List<Expr> parseArguments() {
        advance();

        if (check(TokenType.NOTHING)) {
            advance();
            return new ArrayList<>();
        }

        return parseItems();
    }

    /** One item, or several joined by commas and/or 'and': "a and b", "a, b, c", "a, b, and c". */
    private List<Expr> parseItems() {
        List<Expr> items = new ArrayList<>();
        items.add(parseExpression());

        while (check(TokenType.COMMA) || check(TokenType.AND)) {
            if (check(TokenType.COMMA)) {
                advance();
                if (check(TokenType.AND)) advance();
            } else {
                advance();
            }

            items.add(parseExpression());
        }

        return items;
    }

    /** What custom syntax from libraries sees of the parser. */
    private final class Api implements ParserApi {
        @Override public Token peek() { return Parser.this.peek(); }

        @Override public boolean atWord(String word) {
            Token next = Parser.this.peek();
            return next.isWord && next.value.equals(word);
        }

        @Override public boolean acceptWord(String word) {
            if (!atWord(word)) return false;
            advance();
            return true;
        }

        @Override public Token expectWord(String word) {
            if (!atWord(word)) {
                throw error("SyntaxError", "Expected '" + word + "' here.", "Write '" + word + "' before continuing.");
            }
            return advance();
        }

        @Override public boolean acceptSeparator() {
            if (check(TokenType.COMMA)) {
                advance();
                if (check(TokenType.AND)) advance();
                return true;
            }
            if (check(TokenType.AND)) {
                advance();
                return true;
            }
            return false;
        }

        @Override public boolean atSentenceEnd() { return check(TokenType.PERIOD); }

        @Override public Expr expression() { return parseExpression(); }

        @Override public Expr operand() { return parseOperand(); }

        @Override public List<Expr> items() { return parseItems(); }

        @Override public EppError error(String type, String message, String suggestion) {
            return new EppError(type, Parser.this.peek(), sourceLines, message, suggestion);
        }
    }

    private record LibMatch(Syntax.Binding binding, String name, int count) {}

    /** The longest run of plain words, starting here, that a cited library provides. */
    private LibMatch matchLibraryWord() {
        LibMatch best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).type == TokenType.IDENTIFIER; i++) {
            if (i > 0) candidate.append(' ');
            candidate.append(peekAt(i).value);

            Syntax.Binding binding = functions.containsKey(candidate.toString())
                ? new Syntax.Binding(moduleName, functions.get(candidate.toString()), null, null)
                : syntax.lookup(candidate.toString());
            if (binding != null) best = new LibMatch(binding, candidate.toString(), i + 1);
        }

        return best;
    }

    /**
     * A library constant, or a library function. A function is called as its bare name (no inputs),
     * "name value" (one input), or "name using a, b, and c" (any number of inputs).
     */
    private Expr parseLibraryUse(LibMatch match) {
        List<String> clash = syntax.ambiguousQualifiers(match.name());

        if (clash != null) {
            List<String> ways = new ArrayList<>();
            for (String qualifier : clash) ways.add(qualifier + "'s " + match.name());

            throw new EppError("AmbiguityError", peek(), sourceLines,
                "'" + match.name() + "' is provided by more than one library you cited: " + String.join(" and ", clash) + ".",
                "Say which one you mean: " + String.join(", or ", ways) + ".");
        }

        return useBinding(match);
    }

    /** Is the next thing "library's ..." for a library this file cited (by name or alias)? */
    private boolean atQualifier() {
        Token word = peek();
        return word.type == TokenType.IDENTIFIER
            && peekAt(1).type == TokenType.POSSESSIVE
            && syntax.isQualifier(word.value);
    }

    /** "math's sin 1", "players's player", "shapes's pi times two": a name from one particular library. */
    private Expr parseQualified() {
        Token qualifier = advance();
        advance();   // 's

        LibMatch best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).isWord; i++) {
            if (i > 0) candidate.append(' ');
            candidate.append(peekAt(i).value);
            String name = candidate.toString();

            Syntax.Binding binding = syntax.member(qualifier.value, name);
            if (binding != null) {
                best = new LibMatch(binding, name, i + 1);
            } else if (syntax.isSharedConstant(qualifier.value, name)) {
                best = new LibMatch(null, name, i + 1);
            }
        }

        if (best == null) {
            List<String> known = syntax.membersOf(qualifier.value);
            throw new EppError("ReferenceError", peek(), sourceLines,
                "The '" + qualifier.value + "' library doesn't provide '" + peek().value + "'.",
                known.isEmpty() ? "Check the spelling." : "It provides: " + String.join(", ", known) + ".");
        }

        if (best.binding() == null) {
            // A constant shared by an EPP library: it is already a name in this file.
            Token at = peek();
            for (int i = 0; i < best.count(); i++) advance();
            return new Expr.Variable(at, best.name());
        }

        return useBinding(best);
    }

    private Expr useBinding(LibMatch match) {
        Token start = peek();
        for (int i = 0; i < match.count(); i++) advance();

        Syntax.Binding binding = match.binding();

        if (binding.operand() != null) {
            return new Expr.Ext(start, match.name(), binding.operand().parse(api));
        }

        if (binding.constant() != null) return new Expr.Literal(start, binding.constant());

        FunctionRef function = binding.function();
        List<Expr> args;

        if (check(TokenType.USING)) {
            args = parseArguments();
        } else if (function.arity() == 0) {
            args = new ArrayList<>();
        } else if (function.arity() == 1) {
            args = new ArrayList<>(List.of(parseOperand()));
        } else {
            throw new EppError("ArityError", start, sourceLines,
                "'" + match.name() + "' needs " + function.arity() + " values.",
                "Write: " + match.name() + " using ... (or give it exactly " + function.arity() + " values).");
        }

        if (args.size() != function.arity()) {
            throw new EppError("ArityError", start, sourceLines,
                "'" + match.name() + "' needs " + function.arity() + " value"
                    + (function.arity() == 1 ? "" : "s") + ", but got " + args.size() + ".",
                function.arity() == 0
                    ? "Use '" + match.name() + "' on its own."
                    : "Give it exactly " + function.arity() + " value" + (function.arity() == 1 ? "" : "s") + ".");
        }

        return new Expr.Call(start, function, args);
    }

    private record NameMatch(String key, int count) {}

    /** The longest run of words, starting here, that is a name introduced earlier. */
    private NameMatch matchKnownName() {
        NameMatch best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).isWord; i++) {
            if (i > 0) candidate.append(' ');
            candidate.append(peekAt(i).value);

            if (isKnownName(candidate.toString())) {
                best = new NameMatch(candidate.toString(), i + 1);
            }
        }

        return best;
    }

    private boolean isKnownName(String key) {
        for (Set<String> scope : nameScopes) {
            if (scope.contains(key)) return true;
        }
        return false;
    }

    private void declareName(String key) {
        nameScopes.peek().add(key);
    }

    private List<Token> readWords(String errorType, String message, String suggestion, TokenType... stops) {
        List<Token> words = new ArrayList<>();

        outer:
        while (peek().isWord) {
            for (TokenType stop : stops) {
                if (peek().type == stop) break outer;
            }
            words.add(advance());
        }

        if (words.isEmpty()) {
            throw new EppError(errorType, peek(), sourceLines, message, suggestion);
        }

        return words;
    }

    private String joinWords(List<Token> words) {
        StringBuilder out = new StringBuilder();
        for (Token word : words) {
            if (out.length() > 0) out.append(' ');
            out.append(word.value);
        }
        return out.toString();
    }

    private Token peek() {
        return tokens[pos];
    }

    private Token peekAt(int offset) {
        int index = Math.min(pos + offset, tokens.length - 1);
        return tokens[index];
    }

    private Token advance() {
        Token t = tokens[pos];
        if (t.type != TokenType.EOF) pos++;
        return t;
    }

    private boolean check(TokenType type) {
        return peek().type == type;
    }

    private Token expect(TokenType type, String errorType, String message, String suggestion) {
        if (check(type)) return advance();
        throw new EppError(errorType, peek(), sourceLines, message, suggestion);
    }

    /** 'equals' for giving something a value. 'is' means the same here. */
    private void expectEquals(String message, String suggestion) {
        if (check(TokenType.EQUALS) || check(TokenType.IS)) {
            advance();
            return;
        }

        throw new EppError("SyntaxError", peek(), sourceLines, message, suggestion);
    }

    private void expectStatementPeriod() {
        expectPeriod();
    }

    /** Tokens that can continue a sentence but never start one. */
    private static boolean continuesSentence(TokenType type) {
        return switch (type) {
            case IS, EQUALS, GREATER, LESS, THAN, AND, OR, COMMA, THEN, ELSE, BY,
                 PLUS, MINUS, TIMES, OVER, POWER, ROOT, MODULO -> true;
            default -> false;
        };
    }

    /** 'stop' closes a block by itself. A period after it is still allowed. */
    private void acceptOptionalPeriod() {
        if (check(TokenType.PERIOD)) advance();
    }

    private void expectPeriod() {
        if (check(TokenType.PERIOD)) {
            advance();
            return;
        }

        Token bad = peek();

        if (bad.type == TokenType.EOF || bad.newlineBefore) {
            Token previous = pos > 0 ? tokens[pos - 1] : bad;
            throw new EppError("PunctuationError", previous, sourceLines,
                "Your sentence trails off without a period.",
                "Add '.' at the end of this line.");
        }

        if (bad.type == TokenType.ARTICLE || bad.type == TokenType.PRINT) {
            throw new EppError("PunctuationError", bad, sourceLines,
                "You started a new thought ('" + bad.value + "') before ending the previous sentence with a period.",
                "Put '.' right before '" + bad.value + "'.");
        }

        throw new EppError("SyntaxError", bad, sourceLines,
            "Unexpected '" + bad.value + "' after a value.",
            "Did you misspell an operator, or forget a period?");
    }
}
