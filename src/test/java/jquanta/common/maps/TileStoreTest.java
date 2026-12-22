package jquanta.common.maps;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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
    private byte[] body = PICTURE;
    private String keep = "max-age=43200,s-maxage=300";
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final List<TileStore.Answer> answers = new CopyOnWriteArrayList<>();

    @BeforeEach
    public void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("User-Agent"));
            if (keep != null) {
                exchange.getResponseHeaders().add("Cache-Control", keep);
            }
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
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
        assertTrue(requests.getFirst().matches(".* JQuanta/\\d+\\.\\d+\\.\\d+\\S* \\(\\+https://jquanta\\.dev\\)"),
                requests.getFirst());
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

    @Test
    public void testFileHasTheNameOfTheServerAndThePath() throws IOException {
        store("").get(tile);
        assertEquals(List.of(folder.resolve("localhost/tiles/3/4/2@2x")), files());
    }

    @Test
    public void testOneDayIfTheServerDoesNotSay() throws IOException {
        keep = null;
        store("").get(tile);
        Instant until = Files.getLastModifiedTime(files().getFirst()).toInstant();
        assertEquals(24 * 60, Duration.between(Instant.now(), until).toMinutes(), 1);
    }

    @Test
    public void testOnlyATokenCanBeRefused() {
        for (int wrong : new int[] {401, 403}) {
            status = wrong;
            answers.clear();
            assertThrows(IOException.class, () -> store("").get(tile));
            assertEquals(List.of(TileStore.Answer.NOTHING), answers, "without a token, " + wrong + " is like no answer");
            assertThrows(IOException.class, () -> store(TOKEN).get(tile));
            assertEquals(List.of(TileStore.Answer.NOTHING, TileStore.Answer.REFUSED), answers);
        }
    }

    @Test
    public void testAnErrorOfTheServerIsNotARefusedToken() {
        status = 500;
        TileStore store = store(TOKEN);
        assertThrows(IOException.class, () -> store.get(tile));
        assertThrows(IOException.class, () -> store.get(tile));
        assertEquals(2, requests.size(), "it tries again");
        assertEquals(List.of(TileStore.Answer.NOTHING, TileStore.Answer.NOTHING), answers);
    }

    @Test
    public void testStopsWhenTheProgramStops() {
        Thread.currentThread().interrupt();
        try {
            assertThrows(IOException.class, () -> store("").get(tile));
        } finally {
            assertTrue(Thread.interrupted(), "the thread still knows that it has to stop");
        }
        assertEquals(List.of(), answers);
    }

    @Test
    public void testSoftColorsOfAWholeTile() throws IOException {
        BufferedImage picture = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
        picture.setRGB(0, 0, 0xC8452F);
        picture.setRGB(1, 0, 0x1F5FA8);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", png);
        body = png.toByteArray();

        TileStore store = new TileStore(folder, "", true, answers::add);
        BufferedImage soft = ImageIO.read(store.get(tile));
        assertEquals(TileStore.soften(0xC8452F), soft.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(TileStore.soften(0x1F5FA8), soft.getRGB(1, 0) & 0xFFFFFF);
        assertArrayEquals(store.get(tile).readAllBytes(), Files.readAllBytes(files().getFirst()), "it keeps the soft tile");
    }

    @Test
    public void testSoftColorsNeedAPicture() throws IOException {
        TileStore store = new TileStore(folder, "", true, answers::add);
        assertThrows(IOException.class, () -> store.get(tile));
        assertEquals(List.of(), files());
    }

    @Test
    public void testWorksWithoutRoomOnTheDisk() throws IOException {
        // A file where the folder should be, so nothing can be kept
        Path file = Files.writeString(folder.resolve("full"), "");
        TileStore store = new TileStore(file, "", false, answers::add);
        assertArrayEquals(PICTURE, store.get(tile).readAllBytes());
        assertArrayEquals(PICTURE, store.get(tile).readAllBytes());
        assertEquals(2, requests.size());
        assertEquals(List.of(file), files());
    }

    @Test
    public void testPutDoesNothing() throws IOException {
        TileStore store = store("");
        store.put(tile, new ByteArrayInputStream(PICTURE));
        assertEquals(List.of(), files());
        assertEquals(List.of(), requests);
    }

    @Test
    public void testCleanWithoutAFolder() {
        Path nothing = folder.resolve("nothing");
        new TileStore(nothing, "", false, answers::add).clean();
        assertFalse(Files.exists(nothing));
    }

    @Test
    public void testCleanGoesOnIfAFolderCannotBeRead() throws IOException {
        Path closed = Files.createDirectories(folder.resolve("closed"));
        store("").get(tile);
        Assumptions.assumeTrue(closed.toFile().setReadable(false) && !Files.isReadable(closed), "only if the folder can be closed");
        try {
            assertDoesNotThrow(() -> store("").clean());
        } finally {
            closed.toFile().setReadable(true);
        }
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
