package epp.reader;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import epp.ast.Expr;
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
    private int lastExpressionGroupEnd = -1;
    private boolean groupedExpressionEndedStatement = false;
    private boolean parsingGridDimensions = false;

    public Parser(Token[] tokens, String[] sourceLines) {
        this.tokens = tokens;
        this.sourceLines = sourceLines;
        nameScopes.push(new HashSet<>());
    }

    public Stmt.Block parseProgram() {
        Token start = peek();
        List<Stmt> statements = new ArrayList<>();

        while (!check(TokenType.EOF)) {
            statements.add(parseStatement());
        }

        return new Stmt.Block(start, statements, false);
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
            case WHILE: return parseWhile();
            case FOR: return parseFor();
            case LEAVE: return parseLeave();
            case SKIP: return parseSkip();
            case GIVE: return parseGiveBack();
            case TRY: return parseTry();
            case CLOSE: return parseClose();
            case DO: return parseBlock(true, true);
            case IDENTIFIER:
                throw unknownVariable(first);
            case STOP:
                throw new EppError("SyntaxError", first, sourceLines,
                    "Found 'stop' but there is no open 'do' block to close.",
                    "Remove this 'stop.' or add the 'do' it belongs to.");
            case OTHERWISE:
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
            TokenType.EQUALS);

        String key = joinWords(words);
        requireNotReserved(words, key);
        checkPhonetics(article, words.get(0));

        expect(TokenType.EQUALS, "SyntaxError",
            "Expected 'equals' after '" + key + "'.",
            "Assign a value using 'equals'.");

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

        // A grouped expression ending in stop. has already ended
        // the entire statement, so a following 'if' starts a new statement.
        if (lastExpressionGroupEnd == pos - 1) {
            return value;
        }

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
            expect(TokenType.EQUALS, "SyntaxError",
                "Expected 'equals' after 'it'.",
                "Write: ... else it equals 0.");

            Expr other = parseExpression();

            return new Expr.Conditional(ifToken, condition, value, other);
        }

        return value;
    }

    private void checkPhonetics(Token article, Token noun) {
        if (article.value.equals("the")) return;

        String word = noun.value;
        char firstLetter = Character.toLowerCase(word.charAt(0));

        boolean startsWithVowelSound = "aeiou".indexOf(firstLetter) != -1 || (word.length() == 1 && "fhlmnrsx".indexOf(firstLetter) != -1);

        if (article.value.equals("a") && startsWithVowelSound) {
            throw new EppError("PhoneticsError", article, sourceLines,
                "'a " + word + "' sounds awkward out loud.",
                "Use 'an " + word + "' before a vowel sound.");
        }

        if (article.value.equals("an") && !startsWithVowelSound) {
            throw new EppError("PhoneticsError", article, sourceLines,
                "'an " + word + "' is grammatically incorrect.",
                "Use 'a " + word + "' before a consonant sound.");
        }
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

        while (check(TokenType.OR) && peekAt(1).type == TokenType.IF) {
            advance();
            Token elif = advance();
            Expr elifCondition = parseCondition();
            branches.add(new Stmt.Branch(elifCondition, parseBody(elif, "or if")));
        }

        Stmt otherwise = null;

        if (check(TokenType.OTHERWISE)) {
            Token otherwiseToken = advance();

            otherwise = parseBodyOrSentence(otherwiseToken, "otherwise");
        }

        return new Stmt.If(ifToken, branches, otherwise);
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
                "Define a method with 'to <name> use <inputs> do ... stop.' inside an essay's body.");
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

    /** do ... stop.  When ownScope is false, names stay visible to the caller (essay headers). */
    private Stmt.Block parseBlock(boolean ownScope, boolean runtimeScope) {
        Token doToken = expect(TokenType.DO, "SyntaxError",
            "Expected 'do' to open a block.",
            "Write 'do' and close the block with 'stop.'.");

        if (ownScope) nameScopes.push(new HashSet<>());

        List<Stmt> statements = new ArrayList<>();

        try {
            while (!check(TokenType.STOP)) {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", doToken, sourceLines,
                        "Unclosed 'do' block: I never found its 'stop.'.",
                        "Add 'stop.' to close your 'do' block.");
                }

                statements.add(parseStatement());
            }

            advance();
            expectStatementPeriod();;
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
            "Add 'then' (one sentence) or 'do ... stop.' (several sentences).");
    }

    private Stmt parseClassDefinition(Token article) {
        Token essay = advance();
        advance();

        checkPhonetics(article, essay);

        List<Token> words = readWords(
            "GrammarError",
            "Expected a name after 'essay about'.",
            "Write: an essay about dog equals header do ... stop. body do ... stop. closing do ... stop.",
            TokenType.EQUALS);

        String name = joinWords(words);

        expect(TokenType.EQUALS, "SyntaxError",
            "Expected 'equals' after 'essay about " + name + "'.",
            "Write: an essay about " + name + " equals header do ... stop. body do ... stop. closing do ... stop.");

        classNames.add(name);

        int savedLoop = loopDepth;
        int savedMethod = methodDepth;
        loopDepth = 0;
        methodDepth = 0;

        nameScopes.push(new HashSet<>());

        try {
            expect(TokenType.HEADER, "SyntaxError",
                "An essay must begin with 'header do'.",
                "Write: header do ... stop.");
            Stmt.Block header = parseBlock(false, false);

            expect(TokenType.BODY, "SyntaxError",
                "Expected 'body do' after the header.",
                "Write: body do ... stop.");
            Token bodyDo = expect(TokenType.DO, "SyntaxError",
                "Expected 'do' after 'body'.",
                "Write: body do ... stop.");

            List<Stmt.MethodDef> methods = new ArrayList<>();

            while (!check(TokenType.STOP)) {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", bodyDo, sourceLines,
                        "Unclosed 'body do' block: I never found its 'stop.'.",
                        "Add 'stop.' to close the body.");
                }

                if (!check(TokenType.TO)) {
                    throw new EppError("SyntaxError", peek(), sourceLines,
                        "Inside 'body do' you can only define methods.",
                        "Write: to bark use size do ... stop.");
                }

                methods.add(parseMethod());
            }

            advance(); 
            expectStatementPeriod();

            expect(TokenType.CLOSING, "SyntaxError",
                "Expected 'closing do' after the body.",
                "Write: closing do ... stop.");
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
                "Write: to bark use size do ... stop.");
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

                if (sawComma) {
                    throw new EppError("OxfordCommaError", connector, sourceLines,
                        "Missing Oxford comma before '" + connector.value + "' in your list of conditions.",
                        "Add a comma right before '" + connector.value + "'.");
                }

                if (clauses.size() >= 2) {
                    throw new EppError("OxfordCommaError", connector, sourceLines,
                        "Three or more conditions require commas and an Oxford comma.",
                        "Rewrite as: item 1, item 2, " + connector.value + " item 3.");
                }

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

    private Expr parseClause(ClauseState state) {
        //System.out.println("CONDITION: " + peek().value + " | distance known: " + isKnownName("distance") + " | scopes: " + nameScopes);
        Token first = peek();
        
        if (first.type == TokenType.NOT) {
            advance();
            return new Expr.Not(first, parseClause(state));
        }

        // "x is greater than 3 and less than 5": the subject and 'is' are(shoule be) carried over.
        if (state.subject != null
                && (first.type == TokenType.GREATER || first.type == TokenType.LESS)) {
            return parseComparison(state.subject, state, first);
        }

        Expr expression = parseExpression();

        if (check(TokenType.IS) || check(TokenType.EQUALS)) {
            return parseComparison(expression, state, peek());
        }

        if (state.subject != null) {
            return new Expr.Compare(first, state.subject, state.op, expression, false, true);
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
        } else if (check(TokenType.LESS)) {
            advance();
            expect(TokenType.THAN, "GrammarError",
                "Expected 'than' after 'less'.", "Write 'is less than'.");
            op = CompareOp.LT;
        } else if (check(TokenType.EQUALS)) {
            advance();
        }

        Expr target = parseExpression();

        state.subject = subject;
        state.op = op;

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
    Token doToken = advance();
    //System.out.println("ENTER DO at " + doToken);

    Expr expression = parseExpression();
    //System.out.println("EXPRESSION FINISHED; next = " + peek());

    if (lastExpressionGroupEnd != pos - 1) {
        expect(TokenType.PERIOD, "SyntaxError",
            "Expected '.' before 'stop'.",
            "Write a period before 'stop'.");
    }

    //System.out.println("BEFORE STOP; next = " + peek());

    expect(TokenType.STOP, "SyntaxError",
        "Expected 'stop' to close this expression.",
        "Write 'stop.' after the grouped expression.");

    expect(TokenType.PERIOD, "SyntaxError",
        "Expected '.' after 'stop'.",
        "Write 'stop.' to close the expression.");

    lastExpressionGroupEnd = pos - 1;
    //System.out.println("EXIT DO; next = " + peek());

    return expression;
}
            case SIN:
            case ROUND:
            case COS: {
                Token operator = advance();
                Expr argument = parseOperand();
                return new Expr.MathFunction(operator, argument);
            }

            case IDENTIFIER:
                throw unknownVariable(token);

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

            } else if (next.type == TokenType.IDENTIFIER) {
                List<Token> words = new ArrayList<>();
                while (check(TokenType.IDENTIFIER)) {
                    words.add(advance());
                }

                List<Expr> args = check(TokenType.USING) ? parseArguments() : new ArrayList<>();
                expression = new Expr.MethodCall(words.get(0), expression, joinWords(words), args);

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

    /** one item; or "a and b"; or "a, b, and c" (Oxford comma required for three or more). */
    private List<Expr> parseItems() {
        List<Expr> items = new ArrayList<>();
        items.add(parseExpression());

        boolean sawComma = false;

        while (check(TokenType.COMMA)) {
            advance();
            sawComma = true;

            if (check(TokenType.AND)) {
                advance();
                items.add(parseExpression());
                return items;
            }

            items.add(parseExpression());
        }

        if (check(TokenType.AND)) {
            Token and = advance();

            if (sawComma) {
                throw new EppError("OxfordCommaError", and, sourceLines,
                    "Missing Oxford comma before the final item.",
                    "Write: list of 1, 2, and 3.");
            }

            items.add(parseExpression());
        } else if (sawComma) {
            throw new EppError("OxfordCommaError", peek(), sourceLines,
                "Missing 'and' before the final item.",
                "Write: list of 1, 2, and 3.");
        }

        return items;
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

    private void expectStatementPeriod() {
        if (lastExpressionGroupEnd == pos - 1) {
            return;
        }

        expectPeriod();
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
