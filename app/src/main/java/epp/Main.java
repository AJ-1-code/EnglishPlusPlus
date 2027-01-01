package epp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import epp.errors.EppError;
import epp.lib.Loading.Frontend;
import epp.lib.Loading.LibraryLoader;
import epp.lib.Loading.Research;
import epp.reader.Interpreter;
import epp.runtime.Guts.Module;

public class Main {
    public static void main(String[] args) throws InterruptedException {
        // System.out.println("args: " + args.length);
        if (args.length == 0) {
            System.err.println("GrammarError: You didn't tell me which essay to read.");
            System.err.println("  Usage: english <filename>");
            System.err.println("         english research <Library>.java   (install a Java library)");

            return;
        }

        if (args[0].equals("research")) {
            System.exit(Research.run(java.util.Arrays.copyOfRange(args, 1, args.length)));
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
        Thread runner = new Thread(null, () -> exitCode[0] = runFile(resolvedPath), "epp-main", 512L * 1024 * 1024);

        runner.start();
        runner.join();
        System.out.flush();

        if (exitCode[0] != 0) {
            System.exit(exitCode[0]);
        }
    }

    private static void debugTrace(Throwable error) {
        //set EPP_DEBUG=1 when you want the scary java wall of text
        if (System.getenv("EPP_DEBUG") != null) {
            error.printStackTrace();
        }
    }

    private static int runFile(String filePath) {
        try {
            String code = Files.readString(Path.of(filePath));
            Module main = new Frontend(new LibraryLoader()).compileMain(code, java.nio.file.Path.of(filePath));

            new Interpreter(main).run();

            return 0;
        } catch (EppError e) {
            System.out.flush();
            e.printReport();
            debugTrace(e);

            return 1;
        } catch (StackOverflowError e) {
            System.out.flush();
            System.err.println("RecursionError: the program nested too deeply to continue.");

            return 1;
        } catch (Exception e) {
            System.out.flush();
            System.err.println("InternalError while running '" + filePath + "':");
            e.printStackTrace();

            return 2;
        }
    }
}
