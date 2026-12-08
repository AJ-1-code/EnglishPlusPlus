
package epp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import epp.ast.Stmt;
import epp.errors.EppError;
import epp.reader.Interpreter;
import epp.reader.Lexer;
import epp.reader.Parser;
import epp.token.Token;

public class Main {

    public static void main(String[] args) throws InterruptedException {
        if (args.length == 0) {
            System.err.println("GrammarError: You didn't tell me which essay to read.");
            System.err.println("  Usage: English <filename>");
            return;
        }

        String filePath = args[0];

        if (!filePath.toLowerCase(Locale.ROOT).endsWith(".epp")) {
            filePath += ".epp";
        }

        Path path = Path.of(filePath);

        if (!Files.isRegularFile(path)) {
            System.err.println("FileError: I couldn't find '" + filePath + "'.");
            System.err.println("  Make sure the manuscript exists in your current directory.");
            return;
        }

        final int[] exitCode = {0};
        final String resolvedPath = filePath;

        Thread runner = new Thread(
            null,
            () -> exitCode[0] = runFile(resolvedPath),
            "epp-main",
            512L * 1024 * 1024
        );

        runner.start();
        runner.join();

        System.out.flush();

        if (exitCode[0] != 0) {
            System.exit(exitCode[0]);
        }
    }

    private static int runFile(String filePath) {
        try {
            String code = Files.readString(Path.of(filePath));

            Lexer lexer = new Lexer(code);
            Token[] tokens = lexer.tokenize();

            Parser parser = new Parser(tokens, lexer.getSourceLines());
            Stmt.Block program = parser.parseProgram();

            new Interpreter(program, lexer.getSourceLines()).run();

            return 0;

        } catch (EppError e) {
            System.out.flush();
            e.printReport();
            return 1;

        } catch (Exception e) {
            System.out.flush();
            System.err.println("InternalError while running '" + filePath + "':");
            e.printStackTrace();
            return 2;
        }
    }
}
