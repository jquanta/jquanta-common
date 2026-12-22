package jquanta.common.maps;

import org.jxmapviewer.cache.LocalCache;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/// Gets the tiles of a map from the internet, and keeps them on your disk for as long as the maker of the map wants.
///
/// JXMapViewer2 can do this too. But it writes the full address of a tile in the names of its files and in its messages,
/// and the address of Mapbox contains your token. Here, the token is only added at the very last moment.
class TileStore implements LocalCache {

    enum Answer { TILE, REFUSED, NOTHING }

    static final Path FOLDER = Path.of(System.getProperty("user.home"), ".jquanta", "map-tiles");

    static final String PROGRAM = "JQuanta/" + version() + " (+https://jquanta.dev)";
    private static final Duration ONE_DAY = Duration.ofDays(1);
    private static final Pattern MAX_AGE = Pattern.compile("max-age=(\\d{1,9})");

    private final Path folder;
    private final String token;
    private final boolean softColors;
    private final Consumer<Answer> listener;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile boolean refused;

    /// @param token    is added to every address, or empty if the source needs no token
    /// @param listener hears for every tile how it went
    TileStore(Path folder, String token, boolean softColors, Consumer<Answer> listener) {
        this.folder = folder;
        this.token = token;
        this.softColors = softColors;
        this.listener = listener;
    }

    @Override
    public InputStream get(URL address) throws IOException {
        Path file = file(address);
        byte[] tile = read(file);
        if (tile == null) {
            tile = download(address, file);
        }
        listener.accept(Answer.TILE);
        return new ByteArrayInputStream(tile);
    }

    /// Nothing to do: get already kept the tile.
    @Override
    public void put(URL address, InputStream tile) {
    }

    private Path file(URL address) {
        return folder.resolve(address.getHost() + address.getPath());
    }

    /// The date of the file is not when it was made, but until when we can use it.
    private static byte[] read(Path file) {
        try {
            return isTooOld(file) ? null : Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean isTooOld(Path file) throws IOException {
        return Files.getLastModifiedTime(file).toInstant().isBefore(Instant.now());
    }

    /// An error never tells the address, because of the token.
    private byte[] download(URL address, Path file) throws IOException {
        if (refused) {
            throw new IOException("The token was refused");
        }
        HttpResponse<byte[]> response;
        try {
            URI uri = URI.create(address + (token.isEmpty() ? "" : "?access_token=" + token));
            response = client.send(HttpRequest.newBuilder(uri).header("User-Agent", PROGRAM)
                    .timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            listener.accept(Answer.NOTHING);
            throw new IOException("There is no answer from " + address.getHost());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Stopped");
        }
        int status = response.statusCode();
        if (status != 200) {
            refused = !token.isEmpty() && (status == 401 || status == 403);
            listener.accept(refused ? Answer.REFUSED : Answer.NOTHING);
            throw new IOException(address.getHost() + " answers " + status);
        }
        byte[] tile = softColors ? soften(response.body()) : response.body();
        keep(tile, file, Instant.now().plus(age(response)));
        return tile;
    }

    /// How long we can keep a tile. The server tells it.
    private static Duration age(HttpResponse<?> response) {
        Matcher matcher = MAX_AGE.matcher(response.headers().firstValue("Cache-Control").orElse(""));
        return matcher.find() ? Duration.ofSeconds(Long.parseLong(matcher.group(1))) : ONE_DAY;
    }

    private static void keep(byte[] tile, Path file, Instant until) {
        try {
            Files.createDirectories(file.getParent());
            Path half = Files.createTempFile(file.getParent(), "tile", ".tmp");
            Files.write(half, tile);
            Files.setLastModifiedTime(half, FileTime.from(until));
            // In one step, so another program never sees half a tile
            Files.move(half, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // A full disk, for example. The map still works, it is only slower.
        }
    }

    /// Throws away the tiles that are too old.
    void clean() {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            List<Path> tiles = files.filter(Files::isRegularFile).toList();
            for (Path tile : tiles) {
                if (isTooOld(tile)) {
                    Files.deleteIfExists(tile);
                }
            }
        } catch (IOException | RuntimeException e) {
            // Next time better
        }
    }

    /// Makes the colors softer and lighter, so that your own lines stand out.
    private static byte[] soften(byte[] tile) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(tile));
        if (image == null) {
            throw new IOException("This is not a picture");
        }
        BufferedImage soft = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                soft.setRGB(x, y, soften(image.getRGB(x, y)));
            }
        }
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        ImageIO.write(soft, "png", result);
        return result.toByteArray();
    }

    static int soften(int color) {
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        double gray = 0.3 * red + 0.59 * green + 0.11 * blue;
        return soften(red, gray) << 16 | soften(green, gray) << 8 | soften(blue, gray);
    }

    private static int soften(int part, double gray) {
        double lessColor = 0.55 * part + 0.45 * gray;
        return (int) Math.round(255 - 0.75 * (255 - lessColor));
    }

    /// The version of JQuanta, such as 0.3.0, that Maven writes in `version.properties` when it builds the library.
    private static String version() {
        try (InputStream in = TileStore.class.getResourceAsStream("version.properties")) {
            Properties properties = new Properties();
            if (in != null) {
                properties.load(in);
            }
            String version = properties.getProperty("version", "dev");
            // An editor that builds without Maven may copy the file as it is
            return version.contains("${") ? "dev" : version;
        } catch (IOException e) {
            return "dev";
        }
    }
}
