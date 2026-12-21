package jquanta.common.maps;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * With a small server on this computer, so the test needs no internet.
 */
public class TileStoreTest {

    private static final String TOKEN = "pk.a-secret";
    private static final byte[] PICTURE = {1, 2, 3};

    @TempDir
    Path folder;
    private HttpServer server;
    private URL tile;
    private int status = 200;
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final List<TileStore.Answer> answers = new CopyOnWriteArrayList<>();

    @BeforeEach
    public void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("User-Agent"));
            exchange.getResponseHeaders().add("Cache-Control", "max-age=43200,s-maxage=300");
            exchange.sendResponseHeaders(status, PICTURE.length);
            exchange.getResponseBody().write(PICTURE);
            exchange.close();
        });
        server.start();
        tile = URI.create("http://localhost:" + server.getAddress().getPort() + "/tiles/3/4/2@2x").toURL();
    }

    @AfterEach
    public void stopServer() {
        server.stop(0);
    }

    @Test
    public void testDownloadsOnce() throws IOException {
        TileStore store = store(TOKEN);
        assertArrayEquals(PICTURE, store.get(tile).readAllBytes());
        assertArrayEquals(PICTURE, store.get(tile).readAllBytes());
        assertEquals(1, requests.size());
        assertTrue(requests.getFirst().startsWith("/tiles/3/4/2@2x?access_token=" + TOKEN + " JQuanta/"), requests.getFirst());
        assertEquals(List.of(TileStore.Answer.TILE, TileStore.Answer.TILE), answers);
    }

    @Test
    public void testKeepsATileAsLongAsTheServerWants() throws IOException {
        TileStore store = store("");
        store.get(tile);
        Path file = files().getFirst();
        Instant until = Files.getLastModifiedTime(file).toInstant();
        assertEquals(12 * 60, Duration.between(Instant.now(), until).toMinutes(), 1);

        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minusSeconds(5)));
        store.get(tile);
        assertEquals(2, requests.size());
        store.clean();
        assertEquals(1, files().size());
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minusSeconds(5)));
        store.clean();
        assertEquals(List.of(), files());
    }

    @Test
    public void testTokenIsNotInTheNamesOfFiles() throws IOException {
        store(TOKEN).get(tile);
        assertEquals(1, files().size());
        assertFalse(files().getFirst().toString().contains("secret"));
    }

    @Test
    public void testRefusedTokenIsTriedOnce() {
        status = 401;
        TileStore store = store(TOKEN);
        for (int i = 0; i < 3; i++) {
            Exception error = assertThrows(IOException.class, () -> store.get(tile));
            assertFalse(error.toString().contains("secret"));
        }
        assertEquals(1, requests.size());
        assertEquals(List.of(TileStore.Answer.REFUSED), answers);
    }

    @Test
    public void testNoAnswer() {
        server.stop(0);
        Exception error = assertThrows(IOException.class, () -> store(TOKEN).get(tile));
        assertEquals("There is no answer from localhost", error.getMessage());
        assertNull(error.getCause());
        assertEquals(List.of(TileStore.Answer.NOTHING), answers);
    }

    @Test
    public void testSoftColors() {
        assertEquals(0xFFFFFF, TileStore.soften(0xFFFFFFFF));
        assertEquals(0x404040, TileStore.soften(0xFF000000));
        int red = TileStore.soften(0xFFFF0000);
        assertTrue((red >> 16) > (red & 0xFF) && (red & 0xFF) > 0x40);
    }

    private TileStore store(String token) {
        return new TileStore(folder, token, false, answers::add);
    }

    private List<Path> files() throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }
}
