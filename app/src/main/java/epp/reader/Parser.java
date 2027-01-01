package epp.reader;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

import epp.ast.Expr;
import epp.lib.Loading.CiteScanner;
import epp.lib.ExtStmt;
import epp.lib.ParserApi;
import epp.lib.Loading.FunctionRef;
import epp.lib.Loading.Syntax;
import epp.ast.Expr.CompareOp;
import epp.ast.Stmt;
import epp.ast.Stmt.ListOpKind;
import epp.errors.EppError;
import epp.token.Token;
import epp.token.Token.TokenType;
import epp.value.EppValue.EppType;
import epp.value.EppValue;

public class Parser {
    // welcome to the parser. abandon hope etc
    // control z is your friend. this thing is literally held together by tears, and prayers, so if you decide to download this project, unless you know what your doing, dont. touch. this. class.
    private final Token[] tokens;
    private final String[] sourceLines;
    private int pos = 0;
    private final ArrayDeque<Set<String>> nameScopes = new ArrayDeque<>();
    private final Set<String> classNames = new HashSet<>();
    private int loopDepth = 0;
    private int methodDepth = 0;
    private boolean parsingDimensions = false;
    private int inlineDepth = 0;
    private boolean closesCall = false;
    private boolean inCondition = false;
    private int listDepth = 0;
    private static final Set<String> MUTATORS = Set.of("inc", "dec", "sub", "mul", "div", "pow", "mod");
    private final Set<String> methodNames = new HashSet<>();
    private Map<String, Integer> ownMethods = new HashMap<>();
    private final Syntax syntax;
    private final ParserApi api = new Api();
    private final String moduleName;
    private final Map<String, FunctionRef> functions = new LinkedHashMap<>();
    private final Set<String> topLevelClasses = new LinkedHashSet<>();
    private final Set<String> topLevelConstants = new LinkedHashSet<>();

    private static final class Shared {
        private final Token at;
        private final String name;

        Shared(Token at, String name) {
            this.at = at;
            this.name = name;
        }

        public Token at() {
            return at;
        }

        public String name() {
            return name;
        }
    }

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

        pos = CiteScanner.scan(tokens, sourceLines).end();
        start = peek();

        for (String name : syntax.importedConstants()) {
            declareName(name);
        }

        classNames.addAll(syntax.importedClasses());
        prescanFunctions();

        while (!check(TokenType.EOF)) {
            Stmt statement = parseTopLevelStatement();

            statements.add(statement);

            if (statement instanceof Stmt.Declare d && d.constant()) {
                topLevelConstants.add(d.name());
            }

            if (statement instanceof Stmt.ClassDef c) {
                topLevelClasses.add(c.name());
            }
        }

        resolveShares();

        return new Stmt.Block(start, statements, false);
    }

    public Map<String, FunctionRef> functions() {
        return functions;
    }

    public Set<String> sharedFunctions() {
        return sharedFunctions;
    }

    public Set<String> sharedClasses() {
        return sharedClasses;
    }

    public Set<String> sharedConstants() {
        return sharedConstants;
    }

    private Stmt parseTopLevelStatement() {
        if (check(TokenType.TO)) {
            return parseFunctionDefinition();
        }

        if (check(TokenType.SHARE)) {
            return parseShare();
        }

        return parseStatement();
    }

    private void prescanFunctions() {
        // peek at the whole file first so you can call stuff before you write it
        // yes this reads the tokens twice. yes its intetnional.
        ArrayDeque<Boolean> open = new ArrayDeque<>();
        int essays = 0;
        int start = pos;

        for (int i = start; i < tokens.length; i++) {
            TokenType type = tokens[i].type;

            if (type == TokenType.DO) {
                open.push(false);
            } else if (type == TokenType.ESSAY && i + 1 < tokens.length && tokens[i + 1].type == TokenType.ABOUT && essayDefinitionAt(i)) {
                open.push(true);
                essays++;
            } else if (type == TokenType.DONE && !open.isEmpty()) {
                if (open.pop()) {
                    essays--;
                }
            } else if (type == TokenType.TO && startsSentence(i)) {
                boolean topLevel = open.isEmpty();

                if (!topLevel && essays == 0) {
                    continue;
                }

                pos = i + 1;
                List<Token> words = readMethodName();

                pos = start;

                if (words.isEmpty()) {
                    continue;
                }

                String name = joinWords(words);

                if (topLevel) {
                    pos = i + 1 + words.size();
                    functions.putIfAbsent(name, FunctionRef.forEpp(name, countInputs()));
                    pos = start;
                } else {
                    methodNames.add(name);
                }
            }
        }
    }

    private boolean startsSentence(int i) {
        if (i == 0) {
            return true;
        }

        TokenType before = tokens[i - 1].type;

        return before == TokenType.PERIOD || before == TokenType.DONE || before == TokenType.COLON;
    }

    private boolean essayDefinitionAt(int essay) {
        for (int i = essay + 2; i < tokens.length; i++) {
            if (tokens[i].type == TokenType.COLON) {
                return true;
            }

            if (!tokens[i].isWord || tokens[i].type == TokenType.EQUALS || tokens[i].type == TokenType.USING) {
                return false;
            }
        }

        return false;
    }

    private List<Token> readMethodName() {
        List<Token> words = new ArrayList<>();

        while (check(TokenType.IDENTIFIER) || (words.isEmpty() && check(TokenType.USE))) {
            words.add(advance());
        }

        return words;
    }

    private int countInputs() {
        if (!check(TokenType.USE)) {
            return 0;
        }

        int count = 0;

        do {
            advance();

            if (check(TokenType.AND)) {
                advance();
            }

            if (!peek().isWord) {
                break;
            }

            advance();

            while (check(TokenType.IDENTIFIER) || check(TokenType.AS)) {
                advance();

                if (tokens[pos - 1].type == TokenType.AS) {
                    advance();
                }
            }

            count++;
        } while (moreInputs());

        return count;
    }

    private boolean moreInputs() {
        if (check(TokenType.AND)) {
            return true;
        }

        return check(TokenType.COMMA) && peekAt(1).type != TokenType.THEN;
    }

    private Stmt parseFunctionDefinition() {
        Token to = peek();
        Stmt.MethodDef definition = parseMethod();
        FunctionRef function = functions.get(definition.name());

        if (function == null || function.arity() != definition.params().size()) {
            throw new IllegalStateException("function '" + definition.name() + "' was not found by the pre-scan");
        }

        if (function.definition() != null) {
            throw new EppError("GrammarError", definition.at(), sourceLines, "The function '" + definition.name() + "' is defined twice.", "Give each function a different name.");
        }

        Syntax.Binding clash = syntax.lookup(definition.name());

        if (clash != null) {
            throw new EppError("GrammarError", definition.at(), sourceLines, "'" + definition.name() + "' is already provided by the '" + clash.library() + "' library.", "Pick a different name for this function.");
        }

        function.setDefinition(definition);

        return new Stmt.FunctionDef(to, function);
    }

    private Stmt parseShare() {
        Token share = advance();
        List<String> names = new ArrayList<>();

        while (true) {
            List<Token> words = readWords("GrammarError", "Expected the name of something to share after 'share'.", "Write: share create player and describe player.", TokenType.COMMA, TokenType.AND);
            String name = joinWords(words);

            names.add(name);
            sharedNames.add(new Shared(words.get(0), name));

            if (check(TokenType.COMMA)) {
                advance();

                if (check(TokenType.AND)) {
                    advance();
                }
            } else if (check(TokenType.AND)) {
                advance();
            } else {
                break;
            }
        }

        expectPeriod();

        return new Stmt.Share(share, names);
    }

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
                String hint;

                if (isKnownName(name)) {
                    hint = "Only functions, essays and constants declared with 'the' can be shared, not variables.";
                } else {
                    hint = "Check the spelling, or define it somewhere in this file.";
                }

                throw new EppError("ReferenceError", shared.at(), sourceLines, "'" + name + "' can't be shared, because this file doesn't define a function, essay or 'the' constant with that name.", hint);
            }
        }
    }

    private Stmt parseStatement() {
        // System.out.println("statement starts with: " + peek().value);
        Token first = peek();

        if (atEssayDefinition()) {
            return parseClassDefinition();
        }

        if (first.type == TokenType.ARTICLE && peekAt(1).type == TokenType.IDENTIFIER && !isMutator(peekAt(1).value)) {
            return parseDeclaration();
        }

        if (first.type == TokenType.IDENTIFIER || first.type == TokenType.ARTICLE) {
            Stmt assignment = parseImplicitDeclaration();

            if (assignment != null) {
                return assignment;
            }
        }

        if (first.type == TokenType.IDENTIFIER && ownMethodAt() != null && matchKnownName() == null) {
            return expressionStatement(first);
        }

        if (matchKnownName() != null || first.type == TokenType.IT) {
            return parseNameStatement();
        }

        switch (first.type) {
            case ARTICLE:
                if (peekAt(1).type == TokenType.ESSAY) {
                    return expressionStatement(first);
                }

                return parseDeclaration();

            case ESSAY:
                return expressionStatement(first);

            case LPAREN:
                return expressionStatement(first);

            case PRINT:
                return parsePrint();

            case DEBUG:
                return parseDebug();

            case WRITE:
                return parseWrite();

            case WIPE:
                return parseWipe();

            case IF:
                return parseIf();

            case CHECK:
                return parseCheck();

            case WHEN:
                throw new EppError("SyntaxError", first, sourceLines, "'when' only belongs inside a 'check ... do ... done' block.", "Write: check x do when 1 print x. otherwise print 0. done.");

            case WHILE:
                return parseWhile();

            case FOR:
                return parseFor();

            case LEAVE:
                return parseLeave();

            case SKIP:
                return parseSkip();

            case GIVE:
                return parseGiveBack();

            case TRY:
                return parseTry();

            case CLOSE:
                return parseClose();

            case DO:
                return parseBlock(true);

            case IDENTIFIER:
                if (atQualifier() || matchLibraryWord() != null || matchClassName() != null) {
                    return expressionStatement(first);
                }

                throw unknownVariable(first);

            case EXT: {
                Syntax.Hook<epp.lib.StatementParser> hook = syntax.statement(first.value);

                if (hook == null) {
                    String hint2;

                    if (syntax.verb(first.value) != null) {
                        hint2 = "'" + first.value + "' goes after something, like: my thing " + first.value + " ...";
                    } else {
                        hint2 = "Check how the library that provides '" + first.value + "' expects it to be used.";
                    }

                    throw new EppError("SyntaxError", first, sourceLines, "'" + first.value + "' can't start a sentence here.", hint2);
                }

                advance();
                ExtStmt node = hook.parser().parse(api);

                expectStatementPeriod();

                return new Stmt.Ext(first, first.value, node);
            }

            case CITE:
                throw new EppError("SyntaxError", first, sourceLines, "'cite' sentences must come first in your file.", "Move this 'cite' to the top, before any other sentence.");

            case SHARE:
                throw new EppError("SyntaxError", first, sourceLines, "'share' can only be used at the top level of a file.", "Move this 'share' out of any 'do ... done' block.");

            case TO:
                throw new EppError("SyntaxError", first, sourceLines, "A function can only be defined at the top level of a file.", "Move this 'to' out of any block.");

            case STOP:
                throw stopWasReplaced(first);

            case DONE:
                throw new EppError("SyntaxError", first, sourceLines, "Found 'done' but there is no open block to close.", "Remove this 'done' or add the 'do' it belongs to.");

            case OTHERWISE:
                throw new EppError("SyntaxError", first, sourceLines, "'otherwise' needs an 'if' before it.", "Write: if x is 1 print x. otherwise print 0.");

            case WAIT:
                return parseWait();

            case END:
                return parseEnd();

            case ELSE:

            case CATCH:
                throw new EppError("SyntaxError", first, sourceLines, "'" + first.value + "' has no matching 'if' or 'try' before it.", "Place it directly after the block it belongs to.");

            default:
                throw new EppError("SyntaxError", first, sourceLines, "You cannot start a sentence with '" + first.value + "'.", "Start with a name, 'a', 'an', 'the', 'print', 'if', 'while', 'for' or 'try'.");
        }
    }

    private EppError stopWasReplaced(Token at) {
        return new EppError("SyntaxError", at, sourceLines, "'stop' is no longer part of English++.", "Close blocks with 'done', and group math with parentheses or 'all'.");
    }

    private Stmt expressionStatement(Token first) {
        Expr value = parseExpression();

        expectStatementPeriod();

        return new Stmt.ExprStmt(first, value);
    }

    private boolean isMutator(String word) {
        return MUTATORS.contains(word);
    }

    private Stmt parseImplicitDeclaration() {
        // "x equals 5" with no article.
        int length = 0;

        while (peekAt(length).isWord) {
            TokenType type = peekAt(length).type;

            if (type == TokenType.EQUALS || type == TokenType.IS || type == TokenType.AS || type == TokenType.EXT) {
                break;
            }

            if (type == TokenType.USE || type == TokenType.USING || type == TokenType.ESSAY || type == TokenType.ADD) {
                return null;
            }

            length++;
        }

        if (length == 0) {
            return null;
        }

        TokenType after = peekAt(length).type;
        boolean typed = after == TokenType.AS;

        if (after != TokenType.EQUALS && after != TokenType.IS && !typed) {
            return null;
        }

        NameMatch known = matchKnownName();

        if (known != null && known.count == length) {
            return null;
        }

        if (peek().type == TokenType.ARTICLE) {
            return null;
        }

        List<Token> words = new ArrayList<>();

        for (int i = 0; i < length; i++) {
            words.add(advance());
        }

        String name = joinWords(words);

        if (typed) {
            return finishTypedDeclaration(words.get(0), name, false);
        }

        advance();
        Expr value = parseValueMaybeConditional();

        expectStatementPeriod();
        declareName(name);

        if (value instanceof Expr.Cast cast) {
            return new Stmt.Declare(words.get(0), name, false, value, cast.type());
        }

        return new Stmt.Assign(words.get(0), name, value);
    }

    private Stmt finishTypedDeclaration(Token at, String name, boolean constant) {
        advance();
        EppType type = readType();

        expectStatementPeriod();
        declareName(name);

        return new Stmt.Declare(at, name, constant, null, type);
    }

    private EppType readType() {
        Token word = peek();
        EppType type = EppType.of(word.value);

        if (type == null) {
            throw new EppError("TypeError", word, sourceLines, "'" + word.value + "' is not a type.", "Use integer, decimal, string, boolean, character or nothing.");
        }

        advance();

        return type;
    }

    private EppError unknownVariable(Token name) {
        List<String> libraries = syntax.librariesProviding(name.value);

        if (!libraries.isEmpty()) {
            return new EppError("ReferenceError", name, sourceLines, "Unknown variable or method '" + name.value + "'.", "'" + name.value + "' comes from the '" + libraries.get(0) + "' library. Add 'cite " + libraries.get(0) + ".' at the top of your file.");
        }

        return new EppError("ReferenceError", name, sourceLines, "Unknown variable or method '" + name.value + "'.", "Introduce it first, like: " + name.value + " equals ...");
    }

    private Stmt parseDeclaration() {
        Token article = advance();
        boolean constant = article.value.equals("the");
        List<Token> words = readWords("GrammarError", "Expected a variable name after '" + article.value + "'.", "Write something like: " + article.value + " number one equals 1.", TokenType.EQUALS, TokenType.IS, TokenType.AS);
        String key = joinWords(words);

        requireNotReserved(words, key);

        if (check(TokenType.AS)) {
            return finishTypedDeclaration(words.get(0), key, constant);
        }

        expectEquals("Expected 'equals' after '" + key + "'.", "Assign a value using 'equals' (or 'is', 'set to', 'becomes').");
        Expr init = parseValueMaybeConditional();

        expectStatementPeriod();
        declareName(key);
        EppType type;

        if (init instanceof Expr.Cast cast) {
            type = cast.type();
        } else {
            type = null;
        }

        return new Stmt.Declare(words.get(0), key, constant, init, type);
    }

    private Stmt parseNameStatement() {
        Expr target = parsePrimaryChain(true);
        Token next = peek();

        if (next.type == TokenType.ADD || (next.type == TokenType.IDENTIFIER && isMutator(next.value))) {
            return parseMutation(target);
        }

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

                throw new EppError("SyntaxError", next, sourceLines, "You can only update a variable or an object's field this way.", "Write: <name> equals <value>.  or  <object>'s <field> equals <value>.");
            }

            case REMOVE:

            case INSERT:

            case CLEAR:

            case SET:
                return parseListOperation(target);

            case EXT: {
                Syntax.Hook<epp.lib.VerbParser> hook = syntax.verb(next.value);

                if (hook == null) {
                    throw new EppError("SyntaxError", next, sourceLines, "'" + next.value + "' can't follow '" + describe(target) + "' here.", "Check how the library that provides '" + next.value + "' expects it to be used.");
                }

                advance();
                ExtStmt node = hook.parser().parse(target, api);

                expectStatementPeriod();

                return new Stmt.Ext(next, next.value, node);
            }

            default:
                if (target instanceof Expr.MethodCall || target instanceof Expr.Call) {
                    expectStatementPeriod();
                    return new Stmt.ExprStmt(target.at(), target);
                }

                throw new EppError("SyntaxError", next, sourceLines, "I don't know what to do with '" + describe(target) + "' on its own.", "Update it with 'equals', change it with 'add' or 'inc', or call a method on it.");
        }
    }

    private Stmt parseMutation(Expr target) {
        Token verb = advance();
        boolean step = verb.value.equals("inc") || verb.value.equals("dec");
        Expr value;

        if (step) {
            value = new Expr.Literal(verb, EppValue.number(1));
        } else {
            value = parseExpression();
        }

        expectStatementPeriod();
        TokenType type;

        switch (verb.value) {
            case "sub":

            case "dec": {
                type = TokenType.MINUS;
                break;
            }

            case "mul": {
                type = TokenType.TIMES;
                break;
            }

            case "div": {
                type = TokenType.OVER;
                break;
            }

            case "pow": {
                type = TokenType.POWER;
                break;
            }

            case "mod": {
                type = TokenType.MODULO;
                break;
            }

            default: {
                type = TokenType.PLUS;
                break;
            }
        }

        Token operator = new Token(type, verb.value, verb.line, verb.col);
        String name;

        if (type == TokenType.PLUS && !step) {
            name = "add";
        } else {
            name = verb.value;
        }

        return new Stmt.Mutate(target.at(), target, name, operator, value);
    }

    private String describe(Expr e) {
        if (e instanceof Expr.Variable v) {
            return v.name();
        }

        if (e instanceof Expr.Field f) {
            return f.name();
        }

        return "this";
    }

    private Expr parseValueMaybeConditional() {
        Expr value = parseExpression();

        if (check(TokenType.IF)) {
            Token ifToken = advance();
            Expr condition = parseCondition();

            if (!check(TokenType.ELSE)) {
                throw new EppError("GrammarError", peek(), sourceLines, "A conditional assignment needs an 'else' part.", "Write: a number equals 1 if <condition> else it equals 0.");
            }

            advance();
            expect(TokenType.IT, "SyntaxError", "Expected 'it' after 'else' in a conditional assignment.", "Write: ... else it equals 0.");
            expectEquals("Expected 'equals' after 'it'.", "Write: ... else it equals 0.");
            Expr other = parseExpression();

            return new Expr.Conditional(ifToken, condition, value, other);
        }

        return value;
    }

    private void requireNotReserved(List<Token> words, String key) {
        if (words.size() == 1 && words.get(0).type != TokenType.IDENTIFIER) {
            throw new EppError("GrammarError", words.get(0), sourceLines, "'" + key + "' is a reserved word, so it can't be a name by itself.", "Use two or more words, like 'my " + key + "'.");
        }
    }

    private Stmt parsePrint() {
        Token print = advance();
        Expr value = parseExpression();

        expectStatementPeriod();

        return new Stmt.Print(print, value);
    }

    private Stmt parseWrite() {
        Token write = advance();
        Expr value = parseExpression();

        expectStatementPeriod();

        return new Stmt.Write(write, value);
    }

    private Stmt parseWipe() {
        Token keyword = advance();

        expectStatementPeriod();

        return new Stmt.Wipe(keyword, null);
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
            case REMOVE: {
                if (check(TokenType.ITEM)) {
                    advance();
                    Expr index = parseExpression();

                    expectStatementPeriod();

                    return new Stmt.ListOp(op, target, ListOpKind.REMOVE_AT, index, null, null);
                }

                Expr value = parseExpression();

                expectStatementPeriod();

                return new Stmt.ListOp(op, target, ListOpKind.REMOVE_VALUE, value, null, null);
            }

            case INSERT: {
                Expr value = parseExpression();

                expect(TokenType.AT, "SyntaxError", "Expected 'at' after the value being inserted.", "Write: my list insert 99 at 1.");
                Expr index = parseExpression();

                expectStatementPeriod();

                return new Stmt.ListOp(op, target, ListOpKind.INSERT, value, index, null);
            }

            case CLEAR: {
                expectStatementPeriod();
                return new Stmt.ListOp(op, target, ListOpKind.CLEAR, null, null, null);
            }

            default: {
                if (check(TokenType.AT)) {
                    advance();
                    expect(TokenType.USING, "SyntaxError", "Expected 'using' after 'set at'.", "Write: arr set at using 1, 0, 1 to 5.");
                    List<Expr> indices = parseItems();

                    expect(TokenType.TO, "SyntaxError", "Expected 'to' before the new value.", "Write: arr set at using 1, 0, 1 to 5.");
                    Expr value = parseExpression();

                    expectStatementPeriod();

                    return new Stmt.IndexSet(op, target, indices, value);
                }

                Expr first = parseOperand();
                Expr second = null;

                if (check(TokenType.BY)) {
                    advance();
                    second = parseOperand();
                }

                expect(TokenType.TO, "SyntaxError", "Expected 'to' before the new value.", "Write: my list set 0 to 5.  or  my grid set 0 by 1 to 5.");
                Expr value = parseExpression();

                expectStatementPeriod();

                if (second == null) {
                    return new Stmt.ListOp(op, target, ListOpKind.SET, first, value, null);
                }

                return new Stmt.ListOp(op, target, ListOpKind.SET_CELL, first, second, value);
            }
        }
    }

    private Stmt parseIf() {
        //System.out.println("got an if on line " + peek().line);
        Token ifToken = advance();
        List<Stmt.Branch> branches = new ArrayList<>();
        Expr condition = parseHeadCondition();

        branches.add(new Stmt.Branch(condition, parseBody(ifToken, "if")));

        while ((check(TokenType.OR) || check(TokenType.ELSE) || check(TokenType.OTHERWISE)) && peekAt(1).type == TokenType.IF) {
            advance();
            Token elif = advance();
            Expr elifCondition = parseHeadCondition();

            branches.add(new Stmt.Branch(elifCondition, parseBody(elif, "or if")));
        }

        Stmt otherwise = null;

        if (check(TokenType.OTHERWISE) || check(TokenType.ELSE)) {
            Token otherwiseToken = advance();

            otherwise = parseBody(otherwiseToken, "otherwise");
        }

        return new Stmt.If(ifToken, branches, otherwise);
    }

    private Expr parseHeadCondition() {
        boolean before = inCondition;

        inCondition = true;

        try {
            return parseCondition();
        } finally {
            inCondition = before;
        }
    }

    private Stmt parseCheck() {
        Token checkToken = advance();
        Expr subject = parseExpression();

        expect(TokenType.DO, "SyntaxError", "Expected 'do' after what you are checking.", "Write: check x do when 1 then ... otherwise ... done.");
        List<Stmt.Case> cases = new ArrayList<>();
        Stmt otherwise = null;

        while (true) {
            if (check(TokenType.WHEN)) {
                Token when = advance();

                if (otherwise != null) {
                    throw new EppError("SyntaxError", when, sourceLines, "'when' can't come after 'otherwise'.", "Put 'otherwise' last, just before 'done'");
                }

                List<Expr> values = new ArrayList<>();

                values.add(parseExpression());

                while (atValueSeparator() || check(TokenType.OR)) {
                    if (check(TokenType.COMMA)) {
                        advance();

                        if (check(TokenType.OR)) {
                            advance();
                        }
                    } else {
                        advance();
                    }

                    values.add(parseExpression());
                }

                cases.add(new Stmt.Case(values, parseBody(when, "when")));
            } else if (check(TokenType.OTHERWISE)) {
                Token otherwiseToken = advance();

                if (otherwise != null) {
                    throw new EppError("SyntaxError", otherwiseToken, sourceLines, "A 'check' can only have one 'otherwise'.", "Remove the extra 'otherwise'.");
                }

                otherwise = parseBody(otherwiseToken, "otherwise");
            } else if (check(TokenType.DONE)) {
                advance();
                acceptOptionalPeriod();
                break;
            } else {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", checkToken, sourceLines, "This 'check' is never closed.", "Finish it with 'done'");
                }

                throw new EppError("SyntaxError", peek(), sourceLines, "Expected 'when', 'otherwise', or 'done' inside this 'check', but found '" + peek().value + "'.", "Each case starts with 'when'; finish the check with 'done'");
            }
        }

        if (cases.isEmpty()) {
            throw new EppError("SyntaxError", checkToken, sourceLines, "This 'check' has no 'when' cases.", "Write: check x do when 1 then ... otherwise ... done.");
        }

        return new Stmt.Check(checkToken, subject, cases, otherwise);
    }

    private Stmt parseWhile() {
        Token whileToken = advance();
        Expr condition = parseHeadCondition();

        loopDepth++;
        Stmt body = parseBody(whileToken, "while");

        loopDepth--;

        return new Stmt.While(whileToken, condition, body);
    }

    private Stmt parseFor() {
        Token forToken = advance();
        List<Token> words = readWords("GrammarError", "Expected a loop variable name after 'for'.", "Write: for i in my list do ...  or  for i from 1 to 10 do ...", TokenType.IN, TokenType.FROM);
        String variable = joinWords(words);

        requireNotReserved(words, variable);

        if (check(TokenType.IN)) {
            advance();
            Expr iterable = parseHeadExpression();
            Stmt body = parseLoopBody(forToken, variable);

            return new Stmt.ForEach(forToken, variable, iterable, body);
        }

        if (check(TokenType.FROM)) {
            advance();
            Expr from = parseExpression();

            expect(TokenType.TO, "SyntaxError", "Expected 'to' in a counting loop.", "Write: for i from 1 to 10 do ...");
            Expr to = parseHeadExpression();
            Expr step = null;

            if (check(TokenType.BY)) {
                advance();
                step = parseHeadExpression();
            }

            Stmt body = parseLoopBody(forToken, variable);

            return new Stmt.ForRange(forToken, variable, from, to, step, body);
        }

        throw new EppError("SyntaxError", peek(), sourceLines, "Expected 'in' or 'from' after the loop variable '" + variable + "'.", "Write: for i in my list do ...  or  for i from 1 to 10 do ...");
    }

    private Expr parseHeadExpression() {
        boolean before = inCondition;

        inCondition = true;

        try {
            return parseExpression();
        } finally {
            inCondition = before;
        }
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
            throw new EppError("SyntaxError", leave, sourceLines, "You tried to 'leave.', but you aren't inside a loop!", "Only use 'leave.' inside a 'while' or 'for' loop.");
        }

        return new Stmt.Leave(leave);
    }

    private Stmt parseSkip() {
        Token skip = advance();

        expectStatementPeriod();

        if (loopDepth == 0) {
            throw new EppError("SyntaxError", skip, sourceLines, "You tried to 'skip.', but you aren't inside a loop!", "Only use 'skip.' inside a 'while' or 'for' loop.");
        }

        return new Stmt.Skip(skip);
    }

    private Stmt parseGiveBack() {
        Token give = advance();

        expect(TokenType.BACK, "SyntaxError", "Expected 'back' after 'give'.", "Write: give back 5.  or just: give back.");

        if (methodDepth == 0) {
            throw new EppError("SyntaxError", give, sourceLines, "'give back' only makes sense inside a method.", "Define a method with 'to <name> use <inputs> do ... stop' inside an essay's body.");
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
        Stmt body = parseBody(tryToken, "try");
        Stmt catchBody = null;
        String catchVariable = null;
        Stmt elseBody = null;

        if (check(TokenType.CATCH)) {
            Token catchToken = advance();

            nameScopes.push(new HashSet<>());

            try {
                if (check(TokenType.ARTICLE)) {
                    advance();
                    List<Token> words = readWords("GrammarError", "Expected a name for the error after 'catch'.", "Write: catch the problem do ...", TokenType.DO, TokenType.THEN, TokenType.PRINT);

                    catchVariable = joinWords(words);
                    requireNotReserved(words, catchVariable);
                    declareName(catchVariable);
                }

                catchBody = parseBody(catchToken, "catch");
            } finally {
                nameScopes.pop();
            }
        }

        if (check(TokenType.ELSE)) {
            Token elseToken = advance();

            elseBody = parseBody(elseToken, "else");
        }

        return new Stmt.Try(tryToken, body, catchBody, catchVariable, elseBody);
    }

    private Stmt.Block parseBlock(boolean ownScope) {
        // do ... done. doesnt use stop anymore. 
        Token doToken = expect(TokenType.DO, "SyntaxError", "Expected 'do' to open a block.", "Write 'do' and close the block with 'done'.");

        if (ownScope) {
            nameScopes.push(new HashSet<>());
        }

        List<Stmt> statements = new ArrayList<>();
        int outerInline = inlineDepth;

        inlineDepth = 0;

        try {
            while (!check(TokenType.DONE)) {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", doToken, sourceLines, "Unclosed 'do' block: I never found its 'done'.", "Add 'done' to close your 'do' block.");
                }

                statements.add(parseStatement());
            }

            advance();
        } finally {
            inlineDepth = outerInline;

            if (ownScope) {
                nameScopes.pop();
            }
        }

        acceptOptionalPeriod();

        return new Stmt.Block(doToken, statements, ownScope && needsScope(statements));
    }

    private static boolean needsScope(List<Stmt> statements) {
        for (Stmt statement : statements) {
            if (statement instanceof Stmt.Declare || statement instanceof Stmt.Assign || statement instanceof Stmt.Ext) {
                return true;
            }
        }

        return false;
    }

    private Stmt parseBody(Token owner, String what) {
        // the ", then" thingy. 
        if (check(TokenType.DO)) {
            return parseBlock(true);
        }

        if (check(TokenType.THEN) || check(TokenType.COLON)) {
            advance();
        }

        if (check(TokenType.EOF) || check(TokenType.DONE) || check(TokenType.PERIOD)) {
            throw new EppError("SyntaxError", peek(), sourceLines, "Expected a sentence or 'do' after your '" + what + "' part.", "Write one sentence, or 'do ... done' for several.");
        }

        List<Stmt> statements = new ArrayList<>();
        boolean before = inCondition;

        inCondition = false;
        nameScopes.push(new HashSet<>());
        inlineDepth++;

        try {
            statements.add(parseStatement());

            while (check(TokenType.COMMA) && peekAt(1).type == TokenType.THEN) {
                advance();
                advance();
                statements.add(parseStatement());
            }
        } finally {
            inlineDepth--;
            nameScopes.pop();
            inCondition = before;
        }

        if (statements.size() == 1 && !needsScope(statements)) {
            return statements.get(0);
        }

        return new Stmt.Block(owner, statements, needsScope(statements));
    }

    private boolean atEssayDefinition() {
        int i;

        if (check(TokenType.ARTICLE)) {
            i = 1;
        } else {
            i = 0;
        }

        if (peekAt(i).type != TokenType.ESSAY || peekAt(i + 1).type != TokenType.ABOUT) {
            return false;
        }

        for (int j = i + 2; peekAt(j).isWord; j++) {
            if (peekAt(j).type == TokenType.EQUALS && peekAt(j + 1).type != TokenType.EOF && peekAt(j + 1).type == TokenType.HEADER) {
                throw new EppError("SyntaxError", peekAt(j), sourceLines, "Essays are now written with sections.", "Write: essay about dog: header: ... body: ... closing: ... done.");
            }
        }

        return essayDefinitionAt(pos + i);
    }

    private boolean atSection(TokenType section) {
        return check(section) && peekAt(1).type == TokenType.COLON;
    }

    private Stmt parseClassDefinition() {
        // essays, which is ironic cause i wanted to learn coding to stay as far away from comp as possible.
        if (check(TokenType.ARTICLE)) {
            advance();
        }

        Token essay = advance();

        advance();
        List<Token> words = readWords("GrammarError", "Expected a name after 'essay about'.", "Write: essay about dog: header: ... done.");
        String name = joinWords(words);

        advance();
        classNames.add(name);
        int savedLoop = loopDepth;
        int savedMethod = methodDepth;
        int savedInline = inlineDepth;
        Map<String, Integer> savedMethods = ownMethods;

        loopDepth = 0;
        methodDepth = 0;
        inlineDepth = 0;
        ownMethods = scanOwnMethods();
        nameScopes.push(new HashSet<>());

        try {
            Stmt.Block header = parseSection(essay, TokenType.HEADER);
            List<Stmt.MethodDef> methods = new ArrayList<>();

            if (atSection(TokenType.BODY)) {
                advance();
                advance();

                while (check(TokenType.TO)) {
                    methods.add(parseMethod());
                }

                if (!check(TokenType.DONE) && !atSection(TokenType.CLOSING)) {
                    throw new EppError("SyntaxError", peek(), sourceLines, "Inside 'body:' you can only define methods.", "Write: to bark use size do ... done.");
                }
            }

            Stmt.Block closing = parseSection(essay, TokenType.CLOSING);

            if (!check(TokenType.DONE)) {
                throw new EppError("SyntaxError", peek(), sourceLines, "Expected 'done' to finish 'essay about " + name + "'.", "Sections go in this order: header:, body:, closing:, then done.");
            }

            advance();
            acceptOptionalPeriod();

            return new Stmt.ClassDef(essay, name, header, methods, closing);
        } finally {
            nameScopes.pop();
            ownMethods = savedMethods;
            loopDepth = savedLoop;
            methodDepth = savedMethod;
            inlineDepth = savedInline;
        }
    }

    private Stmt.Block parseSection(Token essay, TokenType section) {
        List<Stmt> statements = new ArrayList<>();

        if (!atSection(section)) {
            return new Stmt.Block(essay, statements, false);
        }

        advance();
        advance();

        if (section == TokenType.CLOSING) {
            nameScopes.push(new HashSet<>());
        }

        try {
            while (!check(TokenType.DONE) && !atSection(TokenType.BODY) && !atSection(TokenType.CLOSING)) {
                if (check(TokenType.EOF)) {
                    throw new EppError("SyntaxError", essay, sourceLines, "This essay is never finished.", "Add 'done.' after its last section.");
                }

                Stmt statement = parseStatement();

                if (section == TokenType.HEADER && statement instanceof Stmt.Assign assign) {
                    statement = new Stmt.Declare(assign.at(), assign.name(), false, assign.value(), null);
                }

                statements.add(statement);
            }
        } finally {
            if (section == TokenType.CLOSING) {
                nameScopes.pop();
            }
        }

        return new Stmt.Block(essay, statements, section == TokenType.CLOSING);
    }

    private Map<String, Integer> scanOwnMethods() {
        Map<String, Integer> found = new HashMap<>();
        int start = pos;
        int depth = 0;

        for (int i = start; i < tokens.length; i++) {
            TokenType type = tokens[i].type;

            if (type == TokenType.DO) {
                depth++;
            } else if (type == TokenType.DONE) {
                if (depth == 0) {
                    break;
                }

                depth--;
            } else if (type == TokenType.TO && depth == 0 && startsSentence(i)) {
                pos = i + 1;
                List<Token> words = readMethodName();

                if (!words.isEmpty()) {
                    found.put(joinWords(words), countInputs());
                }
            }
        }

        pos = start;

        return found;
    }

    private Stmt.MethodDef parseMethod() {
        Token to = advance();
        List<Token> nameWords = readMethodName();

        if (nameWords.isEmpty()) {
            String complaint;

            if (peek().isWord) {
                complaint = "'" + peek().value + "' is a reserved word and can't be a method name.";
            } else {
                complaint = "Expected a method name after 'to'.";
            }

            throw new EppError("GrammarError", peek(), sourceLines, complaint, "Write: to bark use size do ... done.");
        }

        String name = joinWords(nameWords);
        List<String> params = new ArrayList<>();
        List<EppType> types = new ArrayList<>();

        nameScopes.push(new HashSet<>());
        int savedLoop = loopDepth;

        loopDepth = 0;
        methodDepth++;

        try {
            if (check(TokenType.USE)) {
                do {
                    advance();

                    if (check(TokenType.AND)) {
                        advance();
                    }

                    readParameter(params, types);
                } while (moreInputs());
            }

            if (check(TokenType.COMMA) && peekAt(1).type == TokenType.THEN) {
                advance();
            }

            Stmt body = parseBody(to, "method");

            return new Stmt.MethodDef(to, name, params, types, body);
        } finally {
            methodDepth--;
            loopDepth = savedLoop;
            nameScopes.pop();
        }
    }

    private void readParameter(List<String> params, List<EppType> types) {
        if (!peek().isWord) {
            throw new EppError("GrammarError", peek(), sourceLines, "Expected an input name after 'use'.", "Write: to move use dx, dy do ... done.");
        }

        List<Token> words = new ArrayList<>();

        words.add(advance());

        while (check(TokenType.IDENTIFIER)) {
            words.add(advance());
        }

        String param = joinWords(words);

        if (words.get(0).type != TokenType.ARTICLE || words.get(0).value.equals("the")) {
            requireNotReserved(words, param);
        }

        params.add(param);
        declareName(param);
        EppType type = null;

        if (check(TokenType.AS)) {
            advance();
            type = readType();
        }

        types.add(type);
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
            if (atValueSeparator()) {
                Token comma = advance();

                sawComma = true;

                if (check(TokenType.AND) || check(TokenType.OR)) {
                    finalConnector = advance();
                    joins.add(finalConnector);

                    if (check(TokenType.THEN) || check(TokenType.DO) || check(TokenType.PRINT) || check(TokenType.PERIOD) || check(TokenType.ELSE)) {
                        throw new EppError("SyntaxError", comma, sourceLines, "Expected one final condition after '" + finalConnector.value + "'.", "Write something like: if x is 1, 2, or 3 do ...");
                    }
                } else {
                    joins.add(null);
                }
            } else if (check(TokenType.AND) || check(TokenType.OR)) {
                Token connector = advance();

                if (sawComma) {
                    finalConnector = connector;
                }

                joins.add(connector);
            } else {
                break;
            }

            clauses.add(parseClause(state));
        }

        Expr result = clauses.get(0);

        for (int i = 1; i < clauses.size(); i++) {
            Token connector;

            if (sawComma) {
                if (finalConnector != null) {
                    connector = finalConnector;
                } else {
                    connector = syntheticOr(clauses.get(0));
                }
            } else {
                connector = joins.get(i - 1);
            }

            boolean isAnd = connector.type == TokenType.AND;

            result = new Expr.Logic(connector, isAnd, result, clauses.get(i));
        }

        return result;
    }

    private Token syntheticOr(Expr near) {
        Token at = near.at();

        return new Token(TokenType.OR, "or", at.line, at.col);
    }

    private boolean parenthesesHoldCondition() {
        int depth = 0;

        for (int i = 0; pos + i < tokens.length; i++) {
            TokenType type = peekAt(i).type;

            if (type == TokenType.LPAREN) {
                depth++;
            } else if (type == TokenType.RPAREN) {
                depth--;

                if (depth == 0) {
                    return false;
                }
            } else if (type == TokenType.EOF || type == TokenType.PERIOD) {
                return false;
            } else if (type == TokenType.IS || type == TokenType.EQUALS || type == TokenType.GREATER || type == TokenType.LESS || type == TokenType.AND || type == TokenType.OR || type == TokenType.NOT) {
                return true;
            }
        }

        return false;
    }

    private Expr parseClause(ClauseState state) {
        Token first = peek();

        if (first.type == TokenType.NOT) {
            advance();
            return new Expr.Not(first, parseClause(state));
        }

        if (first.type == TokenType.LPAREN && parenthesesHoldCondition()) {
            advance();
            Expr inner = parseCondition();

            if (!check(TokenType.RPAREN)) {
                throw new EppError("PunctuationError", first, sourceLines, "This '(' is never closed.", "Add a ')' after the condition, like: (x is 1 or y is 2).");
            }

            advance();

            return inner;
        }

        if (state.subject != null && (first.type == TokenType.GREATER || first.type == TokenType.LESS || first.type == TokenType.IS || first.type == TokenType.EQUALS)) {
            return parseComparison(state.subject, state, first);
        }

        Expr expression = parseExpression();

        if (check(TokenType.IS) || check(TokenType.EQUALS) || check(TokenType.GREATER) || check(TokenType.LESS)) {
            return parseComparison(expression, state, peek());
        }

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
            expect(TokenType.THAN, "GrammarError", "Expected 'than' after 'greater'.", "Write 'is greater than'.");
            op = CompareOp.GT;

            if (check(TokenType.OR) && peekAt(1).type == TokenType.EQUALS) {
                advance();
                advance();
                op = CompareOp.GE;
            }
        } else if (check(TokenType.LESS)) {
            advance();
            expect(TokenType.THAN, "GrammarError", "Expected 'than' after 'less'.", "Write 'is less than'.");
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
        // left to right. no order of operations. this is a feature
        // please stop commenting about pemdas
        // System.out.println("expr starting at " + peek().value);
        Expr left = parseOperand();

        while (true) {
            TokenType next = peek().type;

            if (isMathOperator(next)) {
                Token op = advance();
                Expr right = parseOperand();

                left = new Expr.Binary(op, left, right);
            } else if (atWordOperator() != null) {
                Token op = readWordOperator(atWordOperator());
                Expr right = parseOperand();

                left = new Expr.Binary(op, left, right);
            } else if (next == TokenType.AS && EppType.of(peekAt(1).value) != null) {
                Token as = advance();

                left = new Expr.Cast(as, left, readType());
            } else if (next == TokenType.ALL && !closesCall) {
                Token all = advance();

                if (!continuesAfterAll()) {
                    throw new EppError("SyntaxError", all, sourceLines, "'all' must be followed by an operation.", "Write: x plus 3 all power 4.");
                }
            } else {
                return left;
            }
        }
    }

    private boolean continuesAfterAll() {
        TokenType next = peek().type;

        return isMathOperator(next) || atWordOperator() != null || next == TokenType.AS || next == TokenType.IS || next == TokenType.EQUALS || next == TokenType.GREATER || next == TokenType.LESS;
    }

    private TokenType atWordOperator() {
        Token first = peek();

        if (first.type != TokenType.IDENTIFIER) {
            return null;
        }

        Token second = peekAt(1);

        if (first.value.equals("bit")) {
            if (second.type == TokenType.AND) {
                return TokenType.BIT_AND;
            }

            if (second.type == TokenType.OR) {
                return TokenType.BIT_OR;
            }

            if (second.value.equals("xor")) {
                return TokenType.BIT_XOR;
            }
        } else if (first.value.equals("shift")) {
            if (second.value.equals("left")) {
                return TokenType.SHIFT_LEFT;
            }

            if (second.value.equals("right")) {
                return TokenType.SHIFT_RIGHT;
            }
        }

        return null;
    }

    private Token readWordOperator(TokenType type) {
        Token first = advance();
        Token second = advance();
        Token op = new Token(type, first.value + " " + second.value, first.line, first.col);

        if (second.line == first.line) {
            op.setSpan(second.col + second.value.length() - first.col);
        }

        return op;
    }

    private boolean isMathOperator(TokenType type) {
        return type == TokenType.PLUS || type == TokenType.MINUS || type == TokenType.TIMES || type == TokenType.OVER || type == TokenType.POWER || type == TokenType.ROOT || type == TokenType.MODULO;
    }

    private Expr parseOperand() {
        // TODO misses articles on some lines.
        Token token = peek();

        if (!parsingDimensions) {
            String shape = shapeAhead();

            if (shape != null) {
                return parseShape(shape);
            }
        }

        if (token.type == TokenType.ARTICLE && peekAt(1).type == TokenType.ESSAY) {
            advance();
            return suffixes(parseNewObject());
        }

        if (token.type == TokenType.IDENTIFIER && token.value.equals("bit") && peekAt(1).type == TokenType.NOT) {
            advance();
            advance();

            return new Expr.BitNot(token, parseOperand());
        }

        if (token.type == TokenType.IDENTIFIER && ownMethodAt() != null && matchKnownName() == null) {
            return parseOwnCall();
        }

        if (token.type == TokenType.IDENTIFIER && peekAt(1).type == TokenType.OF && syntax.collection(token.value) != null) {
            advance();
            advance();

            if (check(TokenType.NOTHING)) {
                advance();
                return new Expr.Collection(token, token.value, syntax.collection(token.value), new ArrayList<>());
            }

            return new Expr.Collection(token, token.value, syntax.collection(token.value), parseItems());
        }

        String essayName;

        if (token.type == TokenType.IDENTIFIER) {
            essayName = matchClassName();
        } else {
            essayName = null;
        }

        if (essayName != null && peekAt(essayName.split(" ").length).type == TokenType.USING) {
            return suffixes(finishNewObject(token, essayName));
        }

        NameMatch name = matchKnownName();
        LibMatch function;

        if (token.type == TokenType.IDENTIFIER) {
            function = matchFunction();
        } else {
            function = null;
        }

        if (function != null && (name == null || function.count() > name.count())) {
            return useBinding(function);
        }

        if (name != null || token.type == TokenType.IT) {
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

            case ITEM: {
                advance();
                Expr index = parseOperand();

                expect(TokenType.OF, "SyntaxError", "Expected 'of' after the item index.", "Write: item 0 of my list.");
                Expr target = parseOperand();

                return new Expr.ItemOf(token, index, target);
            }

            case LENGTH: {
                advance();
                expect(TokenType.OF, "SyntaxError", "Expected 'of' after 'length'.", "Write: length of my list.");

                return new Expr.LengthOf(token, parseOperand());
            }

            case TYPE: {
                advance();
                expect(TokenType.OF, "SyntaxError", "Expected 'of' after 'type'.", "Write: type of my value.");

                return new Expr.TypeOf(token, parseOperand());
            }

            case ESSAY:
                return suffixes(parseNewObject());

            case STOP:
                throw stopWasReplaced(token);

            case DO:
                throw new EppError("SyntaxError", token, sourceLines, "'do' opens a block, so it can't group math any more.", "Use parentheses or 'all'.");

            case LPAREN: {
                Token open = advance();
                boolean before = closesCall;

                closesCall = false;
                Expr inner = parseExpression();

                closesCall = before;

                if (!check(TokenType.RPAREN)) {
                    throw new EppError("PunctuationError", open, sourceLines, "This '(' is never closed.", "Add a ')' after the grouped expression, like: (1 plus 2) times 3.");
                }

                advance();

                return suffixes(inner);
            }

            case IDENTIFIER: {
                if (atQualifier()) {
                    return parseQualified();
                }

                LibMatch library = matchLibraryWord();

                if (library != null) {
                    return parseLibraryUse(library);
                }

                String essay = matchClassName();

                if (essay != null) {
                    return suffixes(finishNewObject(token, essay));
                }

                throw unknownVariable(token);
            }

            default:
                throw new EppError("SyntaxError", token, sourceLines, "Expected a value or variable, but found '" + token.value + "'.", "Provide a string, number, boolean, list, or existing variable name.");
        }
    }

    private String shapeAhead() {
        
        boolean sawBy = false;
        boolean startsWithNumber = check(TokenType.NUMBER);

        if (!startsWithNumber && peekAt(0).type != TokenType.LPAREN && !peek().isWord) {
            return null;
        }

        for (int i = 0; pos + i < tokens.length; i++) {
            Token token = peekAt(i);
            TokenType type = token.type;

            if (token.isWord && type != TokenType.BY) {
                int here = pos;

                pos += i;
                NameMatch name = matchKnownName();

                pos = here;

                if (name != null && name.count > 1) {
                    i += name.count - 1;
                    continue;
                }
            }

            if (type == TokenType.IDENTIFIER && i > 0 && (sawBy || (startsWithNumber && i == 1))) {
                if (syntax.shape(token.value) != null) {
                    return token.value;
                }

                if ((token.value.equals("grid") || token.value.equals("array")) && !isKnownName(token.value)) {
                    throw unknownVariable(token);
                }
            }

            switch (type) {
                case BY: {
                    sawBy = true;
                    break;
                }

                case NUMBER:

                case IDENTIFIER:

                case PLUS:

                case MINUS:

                case TIMES:

                case OVER:

                case POWER:

                case ROOT:

                case MODULO:

                case LPAREN:

                case RPAREN:

                case POSSESSIVE:

                case ALL: {
                    break;
                }

                default: {
                    return null;
                }
            }
        }

        return null;
    }

    private Expr parseShape(String word) {
        Token at = peek();
        List<Expr> dimensions = new ArrayList<>();
        boolean previous = parsingDimensions;

        parsingDimensions = true;

        try {
            dimensions.add(parseExpression());

            while (check(TokenType.BY)) {
                advance();
                dimensions.add(parseExpression());
            }

            if (!(check(TokenType.IDENTIFIER) && peek().value.equals(word))) {
                throw new EppError("SyntaxError", peek(), sourceLines, "Expected '" + word + "' after the dimensions.", "Write: 2 by 3 " + word + ".");
            }

            advance();
        } finally {
            parsingDimensions = previous;
        }

        List<Expr> items = null;
        Expr fill = null;

        if (check(TokenType.OF)) {
            advance();

            if (check(TokenType.PLURAL_NUMBER)) {
                Token token = advance();

                fill = new Expr.Literal(token, EppValue.number(Double.parseDouble(token.value)));
            } else {
                items = parseItems();
            }
        }

        return new Expr.Shaped(at, word, syntax.shape(word), dimensions, items, fill);
    }

    private String matchClassName() {
        String best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).isWord; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

            candidate.append(peekAt(i).value);

            if (classNames.contains(candidate.toString())) {
                best = candidate.toString();
            }
        }

        return best;
    }

    private Expr parseNewObject() {
        Token essay = advance();

        expect(TokenType.ABOUT, "SyntaxError", "Expected 'about' after 'essay'.", "Write: essay about dog.");
        String className = matchClassName();

        if (className == null) {
            throw new EppError("ReferenceError", peek(), sourceLines, "I don't know an essay about '" + peek().value + "'.", "Define it first with: essay about " + peek().value + ": header: ... done.");
        }

        return finishNewObject(essay, className);
    }

    private Expr finishNewObject(Token at, String className) {
        for (int i = className.split(" ").length; i > 0; i--) {
            advance();
        }

        List<Expr> args = new ArrayList<>();
        List<String> names = new ArrayList<>();

        if (check(TokenType.USING)) {
            advance();

            if (check(TokenType.NOTHING)) {
                advance();
            } else {
                listDepth++;

                try {
                    do {
                        names.add(readArgumentName());
                        args.add(parseExpression());
                    } while (acceptItemSeparator());
                } finally {
                    listDepth--;
                }
            }
        }

        return new Expr.NewObject(at, className, args, names);
    }

    private String readArgumentName() {
        int length = 0;

        while (peekAt(length).isWord && peekAt(length).type != TokenType.EQUALS) {
            length++;
        }

        if (length == 0 || peekAt(length).type != TokenType.EQUALS) {
            return null;
        }

        List<Token> words = new ArrayList<>();

        for (int i = 0; i < length; i++) {
            words.add(advance());
        }

        advance();

        return joinWords(words);
    }

    private boolean atValueSeparator() {
        return check(TokenType.COMMA) && peekAt(1).type != TokenType.THEN;
    }

    private boolean acceptItemSeparator() {
        if (atValueSeparator()) {
            advance();

            if (check(TokenType.AND)) {
                advance();
            }

            return true;
        }

        if (check(TokenType.AND)) {
            advance();
            return true;
        }

        return false;
    }

    private Expr parsePrimaryChain(boolean statementMode) {
        NameMatch match = matchKnownName();

        if (match != null) {
            Token start = peek();

            for (int i = 0; i < match.count; i++) {
                advance();
            }

            return suffixes(new Expr.Variable(start, match.key), statementMode);
        }

        if (check(TokenType.IT)) {
            return suffixes(new Expr.SelfRef(advance()), statementMode);
        }

        throw new EppError("SyntaxError", peek(), sourceLines, "Expected a name here.", "Introduce it first with 'a' or 'the'.");
    }

    private Expr suffixes(Expr expression) {
        return suffixes(expression, false);
    }

    private Expr suffixes(Expr expression, boolean statementMode) {
        // TODO "my pet fetch 1, 2" gives both numbers to fetch even inside a print. parentheses for now
        while (true) {
            Token next = peek();

            if (next.type == TokenType.POSSESSIVE) {
                advance();
                expression = new Expr.Field(next, expression, readFieldName());
            } else if (atMethodName(statementMode)) {
                expression = parseMethodCall(expression);
            } else if (!statementMode && next.type == TokenType.GET && peekAt(1).type == TokenType.AT) {
                advance();
                advance();
                expect(TokenType.USING, "SyntaxError", "Expected 'using' after 'get at'.", "Write: arr get at using 1, 0, 1.");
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

    private boolean atMethodName(boolean statementMode) {
        Token next = peek();

        if (next.type == TokenType.USE) {
            return true;
        }

        if (next.type != TokenType.IDENTIFIER || atWordOperator() != null) {
            return false;
        }

        if (parsingDimensions && syntax.shape(next.value) != null) {
            return false;
        }

        if (statementMode && isMutator(next.value) && !methodNames.contains(next.value)) {
            return false;
        }

        if (methodNameLength() > 0) {
            return true;
        }

        return !inCondition || matchFunction() == null;
    }

    private int methodNameLength() {
        int best = 0;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).type == TokenType.IDENTIFIER; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

            candidate.append(peekAt(i).value);

            if (methodNames.contains(candidate.toString())) {
                best = i + 1;
            }
        }

        return best;
    }

    private Expr parseMethodCall(Expr holder) {
        List<Token> words = new ArrayList<>();
        int length = methodNameLength();

        if (check(TokenType.USE)) {
            words.add(advance());
        } else if (length > 0) {
            for (int i = 0; i < length; i++) {
                words.add(advance());
            }
        } else {
            do {
                words.add(advance());
            } while (check(TokenType.IDENTIFIER) && matchKnownName() == null && matchFunction() == null && atWordOperator() == null);
        }

        String name = joinWords(words);
        int arity;

        if (holder instanceof Expr.SelfRef) {
            arity = ownMethods.getOrDefault(name, -1);
        } else {
            arity = -1;
        }

        List<Expr> args = parseCallArguments(words.get(0), name, arity, false);

        return new Expr.MethodCall(words.get(0), holder, name, args);
    }

    private String ownMethodAt() {
        String best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).type == TokenType.IDENTIFIER; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

            candidate.append(peekAt(i).value);

            if (ownMethods.containsKey(candidate.toString())) {
                best = candidate.toString();
            }
        }

        return best;
    }

    private Expr parseOwnCall() {
        String name = ownMethodAt();
        Token start = peek();

        for (int i = name.split(" ").length; i > 0; i--) {
            advance();
        }

        List<Expr> args = parseCallArguments(start, name, ownMethods.get(name), false);

        return suffixes(new Expr.MethodCall(start, new Expr.SelfRef(start), name, args));
    }

    private List<Expr> parseCallArguments(Token at, String name, int arity, boolean tight) {
        // no "using" anymore so now we have to guess where the values stop
        if (check(TokenType.USING)) {
            return parseArguments();
        }

        List<Expr> args = new ArrayList<>();

        if (arity == 0 || !startsValue()) {
            if (arity > 0) {
                throw arityError(at, name, arity, 0);
            }

            return args;
        }

        boolean before = closesCall;
        boolean dimensions = parsingDimensions;

        parsingDimensions = false;

        try {
            while (true) {
                closesCall = arity < 0 || args.size() == arity - 1;
                int nested;

                if (closesCall) {
                    nested = 0;
                } else {
                    nested = 1;
                }

                listDepth += nested;

                try {
                    Expr argument;

                    if (tight) {
                        argument = parseOperand();
                    } else {
                        argument = parseExpression();
                    }

                    args.add(argument);
                } finally {
                    listDepth -= nested;
                }

                if (args.size() == arity) {
                    break;
                }

                if (!atValueSeparator()) {
                    break;
                }

                int mark = pos;

                advance();

                if (check(TokenType.AND)) {
                    advance();
                }

                if (!startsValue()) {
                    pos = mark;
                    break;
                }
            }
        } finally {
            closesCall = before;
            parsingDimensions = dimensions;
        }

        if (arity >= 0 && args.size() != arity) {
            throw arityError(at, name, arity, args.size());
        }

        if (arity > 0 && listDepth == 0 && !inCondition && atValueSeparator()) {
            throw arityError(at, name, arity, arity + 1);
        }

        return args;
    }

    private EppError arityError(Token at, String name, int arity, int given) {
        String s2;

        if (arity == 1) {
            s2 = "";
        } else {
            s2 = "s";
        }

        String howMany;

        if (given > arity) {
            howMany = "more";
        } else {
            howMany = String.valueOf(given);
        }

        return new EppError("ArityError", at, sourceLines, "'" + name + "' needs " + arity + " value" + s2 + ", but got " + howMany + ".", "Separate the values with commas, like: " + name + " 1, 2.");
    }

    private boolean startsValue() {
        // System.out.println("could this be a value? " + peek().value);
        Token token = peek();

        switch (token.type) {
            case NUMBER:

            case STRING:

            case BOOLEAN:

            case NOTHING:

            case LPAREN:

            case IT:

            case ESSAY:

            case EXT: {
                return token.type != TokenType.EXT || syntax.verb(token.value) == null;
            }

            case ARTICLE: {
                return peekAt(1).type == TokenType.ESSAY || matchKnownName() != null;
            }

            case IDENTIFIER: {
                if (token.value.equals("bit") && peekAt(1).type == TokenType.NOT) {
                    return true;
                }

                if (atWordOperator() != null) {
                    return false;
                }

                return matchKnownName() != null || matchLibraryWord() != null || ownMethodAt() != null || matchClassName() != null || atQualifier() || shapeAhead() != null || (peekAt(1).type == TokenType.OF && syntax.collection(token.value) != null);
            }

            case ITEM:

            case LENGTH:

            case TYPE: {
                return peekAt(1).type == TokenType.OF || token.type == TokenType.ITEM;
            }

            default: {
                return false;
            }
        }
    }

    private boolean atMutation() {
        String word = peek().value;

        if (!isMutator(word)) {
            return false;
        }

        Token next = peekAt(1);

        if (word.equals("inc") || word.equals("dec")) {
            return next.type == TokenType.PERIOD || next.type == TokenType.COMMA;
        }

        if (next.type == TokenType.NUMBER || next.type == TokenType.STRING || next.type == TokenType.LPAREN || next.type == TokenType.IT) {
            return true;
        }

        advance();
        boolean value = matchKnownName() != null;

        pos--;

        return value;
    }

    private String readFieldName() {
        if (!peek().isWord) {
            throw new EppError("SyntaxError", peek(), sourceLines, "Expected a field name after \"'s\".", "Write: my dog's x");
        }

        List<Token> words = new ArrayList<>();

        words.add(advance());

        while (check(TokenType.IDENTIFIER) && atWordOperator() == null && !atMutation()) {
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

    private List<Expr> parseItems() {
        List<Expr> items = new ArrayList<>();
        boolean before = closesCall;

        closesCall = false;
        listDepth++;

        try {
            items.add(parseExpression());

            while (acceptItemSeparator()) {
                items.add(parseExpression());
            }
        } finally {
            closesCall = before;
            listDepth--;
        }

        return items;
    }

    private final class Api implements ParserApi {
        @Override
        public Token peek() {
            return Parser.this.peek();
        }

        @Override
        public boolean atWord(String word) {
            Token next = Parser.this.peek();

            return next.isWord && next.value.equals(word);
        }

        @Override
        public boolean acceptWord(String word) {
            if (!atWord(word)) {
                return false;
            }

            advance();

            return true;
        }

        @Override
        public Token expectWord(String word) {
            if (!atWord(word)) {
                throw error("SyntaxError", "Expected '" + word + "' here.", "Write '" + word + "' before continuing.");
            }

            return advance();
        }

        @Override
        public boolean acceptSeparator() {
            if (atValueSeparator()) {
                advance();

                if (check(TokenType.AND)) {
                    advance();
                }

                return true;
            }

            if (check(TokenType.AND)) {
                advance();
                return true;
            }

            return false;
        }

        @Override
        public boolean atSentenceEnd() {
            return check(TokenType.PERIOD);
        }

        @Override
        public Expr expression() {
            return parseExpression();
        }

        @Override
        public Expr operand() {
            return parseOperand();
        }

        @Override
        public List<Expr> items() {
            return parseItems();
        }

        @Override
        public EppError error(String type, String message, String suggestion) {
            return new EppError(type, Parser.this.peek(), sourceLines, message, suggestion);
        }
    }

    private static final class LibMatch {
        private final Syntax.Binding binding;
        private final String name;
        private final int count;

        LibMatch(Syntax.Binding binding, String name, int count) {
            this.binding = binding;
            this.name = name;
            this.count = count;
        }

        public Syntax.Binding binding() {
            return binding;
        }

        public String name() {
            return name;
        }

        public int count() {
            return count;
        }
    }

    private LibMatch matchFunction() {
        LibMatch best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).type == TokenType.IDENTIFIER; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

            candidate.append(peekAt(i).value);
            FunctionRef function = functions.get(candidate.toString());

            if (function != null) {
                best = new LibMatch(new Syntax.Binding(moduleName, function, null, null), candidate.toString(), i + 1);
            }
        }

        return best;
    }

    private LibMatch matchLibraryWord() {
        LibMatch best = matchFunction();
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).type == TokenType.IDENTIFIER; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

            candidate.append(peekAt(i).value);
            Syntax.Binding binding = syntax.lookup(candidate.toString());

            if (binding != null && (best == null || i + 1 > best.count())) {
                best = new LibMatch(binding, candidate.toString(), i + 1);
            }
        }

        return best;
    }

    private Expr parseLibraryUse(LibMatch match) {
        List<String> clash = syntax.ambiguousQualifiers(match.name());

        if (clash != null) {
            List<String> ways = new ArrayList<>();

            for (String qualifier : clash) {
                ways.add(qualifier + "'s " + match.name());
            }

            throw new EppError("AmbiguityError", peek(), sourceLines, "'" + match.name() + "' is provided by more than one library you cited: " + String.join(" and ", clash) + ".", "Say which one you mean: " + String.join(", or ", ways) + ".");
        }

        return useBinding(match);
    }

    private boolean atQualifier() {
        Token word = peek();

        return word.type == TokenType.IDENTIFIER && peekAt(1).type == TokenType.POSSESSIVE && syntax.isQualifier(word.value);
    }

    private Expr parseQualified() {
        Token qualifier = advance();

        advance();
        LibMatch best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).isWord; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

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
            String hint3;

            if (known.isEmpty()) {
                hint3 = "Check the spelling.";
            } else {
                hint3 = "It provides: " + String.join(", ", known) + ".";
            }

            throw new EppError("ReferenceError", peek(), sourceLines, "The '" + qualifier.value + "' library doesn't provide '" + peek().value + "'.", hint3);
        }

        if (best.binding() == null) {
            Token at = peek();

            for (int i = 0; i < best.count(); i++) {
                advance();
            }

            return new Expr.Variable(at, best.name());
        }

        return useBinding(best);
    }

    private Expr useBinding(LibMatch match) {
        Token start = peek();

        for (int i = 0; i < match.count(); i++) {
            advance();
        }

        Syntax.Binding binding = match.binding();

        if (binding.operand() != null) {
            return suffixes(new Expr.Ext(start, match.name(), binding.operand().parse(api)));
        }

        if (binding.constant() != null) {
            return new Expr.Literal(start, binding.constant());
        }

        FunctionRef function = binding.function();
        boolean tight = !function.isEpp() && function.arity() == 1;
        List<Expr> args = parseCallArguments(start, match.name(), function.arity(), tight);

        if (args.size() != function.arity()) {
            throw arityError(start, match.name(), function.arity(), args.size());
        }

        return suffixes(new Expr.Call(start, function, args));
    }

    private static final class NameMatch {
        private final String key;
        private final int count;

        NameMatch(String key, int count) {
            this.key = key;
            this.count = count;
        }

        public String key() {
            return key;
        }

        public int count() {
            return count;
        }
    }

    private NameMatch matchKnownName() {
        NameMatch best = null;
        StringBuilder candidate = new StringBuilder();

        for (int i = 0; i < 12 && peekAt(i).isWord; i++) {
            if (i > 0) {
                candidate.append(' ');
            }

            candidate.append(peekAt(i).value);

            if (isKnownName(candidate.toString())) {
                best = new NameMatch(candidate.toString(), i + 1);
            }
        }

        return best;
    }

    private boolean isKnownName(String key) {
        for (Set<String> scope : nameScopes) {
            if (scope.contains(key)) {
                return true;
            }
        }

        return false;
    }

    private void declareName(String key) {
        nameScopes.peek().add(key);
    }

    private List<Token> readWords(String errorType, String message, String suggestion, TokenType... stops) {
        List<Token> words = new ArrayList<>();

        outer: while (peek().isWord) {
            for (TokenType stop : stops) {
                if (peek().type == stop) {
                    break outer;
                }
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
            if (out.length() > 0) {
                out.append(' ');
            }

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

        if (t.type != TokenType.EOF) {
            pos++;
        }

        return t;
    }

    private boolean check(TokenType type) {
        return peek().type == type;
    }

    private Token expect(TokenType type, String errorType, String message, String suggestion) {
        if (check(type)) {
            return advance();
        }

        throw new EppError(errorType, peek(), sourceLines, message, suggestion);
    }

    private void expectEquals(String message, String suggestion) {
        if (check(TokenType.EQUALS) || check(TokenType.IS)) {
            advance();
            return;
        }

        throw new EppError("SyntaxError", peek(), sourceLines, message, suggestion);
    }

    private void expectStatementPeriod() {
        if (inlineDepth > 0 && check(TokenType.COMMA) && peekAt(1).type == TokenType.THEN) {
            return;
        }

        expectPeriod();
    }

    private void acceptOptionalPeriod() {
        if (check(TokenType.PERIOD)) {
            advance();
        }
    }

    private void expectPeriod() {
        if (check(TokenType.PERIOD)) {
            advance();
            return;
        }

        Token bad = peek();

        if (bad.type == TokenType.STOP) {
            throw stopWasReplaced(bad);
        }

        if (bad.type == TokenType.EOF || bad.newlineBefore) {
            Token previous;

            if (pos > 0) {
                previous = tokens[pos - 1];
            } else {
                previous = bad;
            }

            throw new EppError("PunctuationError", previous, sourceLines, "Your sentence trails off without a period.", "Add '.' at the end of this line.");
        }

        if (bad.type == TokenType.ARTICLE || bad.type == TokenType.PRINT) {
            throw new EppError("PunctuationError", bad, sourceLines, "You started a new thought ('" + bad.value + "') before ending the previous sentence with a period.", "Put '.' right before '" + bad.value + "'.");
        }

        throw new EppError("SyntaxError", bad, sourceLines, "Unexpected '" + bad.value + "' after a value.", "Did you misspell an operator, or forget a period?");
    }
}
