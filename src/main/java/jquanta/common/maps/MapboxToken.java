package jquanta.common.maps;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Finds your Mapbox token. It looks in the environment variable MAPBOX_ACCESS_TOKEN first. After that, it looks for a
/// file with the name .env, in the folder where your program runs and in all folders above it.
///
/// A token is a secret. So it is never part of a message, and it is not in the text of this record.
///
/// @param value the token itself, or empty if you have none
/// @param place where it was found, for messages
record MapboxToken(String value, String place) {

    static final String NAME = "MAPBOX_ACCESS_TOKEN";
    /// Between quotes, perhaps with a note behind it, such as "pk.abc" # my token.
    private static final Pattern QUOTED = Pattern.compile("([\"'])(.*?)\\1\\s*(#.*)?");

    static MapboxToken find() {
        return find(System.getenv(), Path.of("").toAbsolutePath());
    }

    static MapboxToken find(Map<String, String> environment, Path folder) {
        String variable = environment.getOrDefault(NAME, "").strip();
        if (!variable.isEmpty()) {
            return new MapboxToken(variable, "the environment variable " + NAME);
        }
        for (Path place = folder; place != null; place = place.getParent()) {
            Path file = place.resolve(".env");
            Optional<String> token = read(file);
            if (token.isPresent()) {
                return new MapboxToken(token.get(), file.toString());
            }
        }
        return new MapboxToken("", "");
    }

    private static Optional<String> read(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            // This encoding accepts every file, so a strange letter in a note is no problem
            return Files.readAllLines(file, StandardCharsets.ISO_8859_1).stream()
                    // Notepad may begin the file with an invisible mark, which is ï»¿ in this encoding
                    .map(line -> line.replaceFirst("^\u00EF\u00BB\u00BF", "").strip().replaceFirst("^export\\s+", ""))
                    .filter(line -> line.matches(NAME + "\\s*=.*"))
                    .map(line -> value(line.substring(line.indexOf('=') + 1)))
                    .filter(token -> !token.isEmpty())
                    .findFirst();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /// The value behind the = sign, without quotes around it, and without a note behind it: `pk.abc # my token` is pk.abc.
    private static String value(String text) {
        Matcher quoted = QUOTED.matcher(text.strip());
        if (quoted.matches()) {
            return quoted.group(2);
        }
        return text.replaceFirst("(^|\\s)#.*$", "").strip();
    }

    boolean exists() {
        return !value.isEmpty();
    }

    /// Public tokens start with pk. A secret token (sk) can change your account, so it doesn't belong here.
    boolean isPublic() {
        return value.matches("pk\\.[A-Za-z0-9._-]+");
    }

    @Override
    public String toString() {
        return exists() ? "a token from " + place : "no token";
    }
}
