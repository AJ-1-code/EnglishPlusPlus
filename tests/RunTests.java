import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class RunTests {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("Usage: java tests/RunTests.java <command that runs EPP...>");
            System.exit(2);
        }

        Path work = Files.createTempDirectory("epp tests with spaces");
        List<Path> cases = new ArrayList<>();

        try (DirectoryStream<Path> files = Files.newDirectoryStream(Path.of("tests", "cases"), "*.epp")) {
            files.forEach(cases::add);
        }

        Collections.sort(cases);
        int failed = 0;

        for (Path test : cases) {
            String base = test.getFileName().toString().replace(".epp", "");
            Path program = Files.copy(test, work.resolve(base + ".epp"));
            List<String> command = new ArrayList<>(List.of(args));

            command.add(program.toString());
            Path out = work.resolve(base + ".stdout");
            Path err = work.resolve(base + ".stderr");
            ProcessBuilder builder = new ProcessBuilder(command).redirectOutput(out.toFile()).redirectError(err.toFile());

            builder.environment().put("EPP_HOME", work.resolve("home").toString());
            Process process = builder.start();
            boolean finished = process.waitFor(30, TimeUnit.SECONDS);

            if (!finished) {
                process.destroyForcibly();
            }

            String actual = read(out);
            String errors = read(err);
            Path errorFile = test.resolveSibling(base + ".err");
            String expectedError = Files.exists(errorFile) ? Files.readString(errorFile).strip() : null;
            boolean passed = finished && actual.equals(read(test.resolveSibling(base + ".out"))) && (expectedError == null ? process.exitValue() == 0 && errors.isEmpty() : process.exitValue() != 0 && errors.contains(expectedError) && !errors.contains("\tat "));

            if (!passed) {
                failed++;
                System.out.println("FAIL " + base + "\n stdout \n" + actual + "stderr \n" + errors);
            }
        }

        System.out.println((cases.size() - failed) + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static String read(Path file) throws Exception {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
