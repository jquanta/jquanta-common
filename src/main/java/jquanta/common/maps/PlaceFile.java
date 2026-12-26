package jquanta.common.maps;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.function.ObjIntConsumer;

/// Reads a file with places from src/main/resources. Every line is one place. Empty lines, and lines that start with #, are
/// skipped.
final class PlaceFile {

    /// Excel and Notepad on Windows put this invisible letter at the start of a file in UTF-8.
    private static final String BYTE_ORDER_MARK = "\uFEFF";

    private final String path;

    PlaceFile(String name) {
        path = name.startsWith("/") ? name : "/" + name;
    }

    /// Gives every line that isn't skipped, without the spaces around it, and its number in the file.
    void forEachLine(ObjIntConsumer<String> action) {
        InputStream file = PlaceFile.class.getResourceAsStream(path);
        if (file == null) {
            throw new IllegalArgumentException("There is no file " + path + ". Is it in src/main/resources" + path + "?");
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8))) {
            int number = 0;
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                number++;
                if (number == 1 && line.startsWith(BYTE_ORDER_MARK)) {
                    line = line.substring(1);
                }
                if (!line.isBlank() && !line.strip().startsWith("#")) {
                    action.accept(line.strip(), number);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + path, e);
        }
    }

    /// The place on a line: the latitude and the longitude, with a comma between them.
    GeoPlace place(String line, int number) {
        String[] parts = line.split(",", -1);
        try {
            if (parts.length == 2) {
                return new GeoPlace(Double.parseDouble(parts[0].strip()), Double.parseDouble(parts[1].strip()));
            }
        } catch (IllegalArgumentException e) {
            // Not a number, or a place that doesn't exist: the message below helps with both
        }
        throw new IllegalArgumentException("Line " + number + " of " + path + " is not a place: \"" + line
                + "\". Write the latitude and the longitude, such as 52.09, 5.12");
    }
}
