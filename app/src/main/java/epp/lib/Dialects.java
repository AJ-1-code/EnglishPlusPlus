package epp.lib;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;

import epp.reader.Vocabulary;

/**
 * Finds the dialect named by "set dialect to ...". A dialect is a vocabulary file called name.dialect,
 * found next to the program, then in the shared dialects folder, then among the ones built into EPP.
 */
public final class Dialects {

    private Dialects() {}

    private static final List<String> BUILT_IN = List.of("code", "pirate");

    /** @return the dialect's rules, or null if there is no dialect with that name. */
    public static Vocabulary find(String name, Path directory) throws IOException {
        for (Path folder : List.of(directory, LibraryLoader.dialectsDir())) {
            Path file = folder.resolve(name + ".dialect");
            if (Files.isRegularFile(file)) {
                return Vocabulary.parse(Files.readString(file, StandardCharsets.UTF_8), file.getFileName().toString(), false);
            }
        }

        if (BUILT_IN.contains(name)) {
            try (InputStream in = Dialects.class.getResourceAsStream("/epp/dialects/" + name + ".dialect")) {
                if (in != null) {
                    return Vocabulary.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), name + ".dialect", false);
                }
            }
        }

        return null;
    }

    public static List<String> available(Path directory) {
        TreeSet<String> names = new TreeSet<>(BUILT_IN);

        for (Path folder : List.of(directory, LibraryLoader.dialectsDir())) {
            if (!Files.isDirectory(folder)) continue;

            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.dialect")) {
                for (Path file : files) {
                    String fileName = file.getFileName().toString();
                    names.add(fileName.substring(0, fileName.length() - ".dialect".length()));
                }
            } catch (IOException ignored) {
                // An unreadable folder just doesn't add any names to the list.
            }
        }

        return List.copyOf(names);
    }
}
