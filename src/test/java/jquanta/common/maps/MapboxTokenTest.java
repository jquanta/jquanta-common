package jquanta.common.maps;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class MapboxTokenTest {

    @TempDir
    Path folder;

    @Test
    public void testEnvironmentVariableComesFirst() throws IOException {
        write(folder, "MAPBOX_ACCESS_TOKEN=pk.file");
        assertEquals("pk.variable", MapboxToken.find(Map.of("MAPBOX_ACCESS_TOKEN", " pk.variable "), folder).value());
        assertEquals("pk.file", MapboxToken.find(Map.of("MAPBOX_ACCESS_TOKEN", ""), folder).value());
    }

    @Test
    public void testFileInAFolderAbove() throws IOException {
        write(folder, "# My token\n\nexport MAPBOX_ACCESS_TOKEN = \"pk.above\"\n");
        Path project = Files.createDirectories(folder.resolve("projects/physics"));
        assertEquals("pk.above", MapboxToken.find(Map.of(), project).value());
        // A file without a token doesn't stop the search
        write(project, "OTHER=1\n#MAPBOX_ACCESS_TOKEN=pk.old\nMAPBOX_ACCESS_TOKEN=\n");
        assertEquals("pk.above", MapboxToken.find(Map.of(), project).value());
        write(project, "MAPBOX_ACCESS_TOKEN='pk.near'");
        assertEquals("pk.near", MapboxToken.find(Map.of(), project).value());
    }

    @Test
    public void testExampleFileHasNoToken() throws IOException {
        Files.copy(Path.of(".env.example"), folder.resolve(".env"));
        assertFalse(MapboxToken.find(Map.of(), folder).exists());
    }

    @Test
    public void testOnlyPublicTokens() {
        assertTrue(new MapboxToken("pk.eyJ1.a-b_c", "").isPublic());
        assertFalse(new MapboxToken("sk.secret", "").isPublic());
        assertFalse(new MapboxToken("pk.a b", "").isPublic());
        assertFalse(new MapboxToken("", "").isPublic());
    }

    @Test
    public void testTokenIsNotInTheText() {
        assertEquals("a token from here", new MapboxToken("pk.secret", "here").toString());
    }

    @Test
    public void testNoTokenInTheText() {
        MapboxToken none = new MapboxToken("", "here");
        assertFalse(none.exists());
        assertNotEquals(new MapboxToken("pk.secret", "here").toString(), none.toString());
    }

    @Test
    public void testFileThatCannotBeReadIsSkipped() throws IOException {
        write(folder, "MAPBOX_ACCESS_TOKEN=pk.above");
        Path project = Files.createDirectories(folder.resolve("physics"));
        write(project, "MAPBOX_ACCESS_TOKEN=pk.closed");
        File closed = project.resolve(".env").toFile();
        Assumptions.assumeTrue(closed.setReadable(false) && !closed.canRead(), "only if the file can be closed");
        try {
            assertEquals("pk.above", MapboxToken.find(Map.of(), project).value());
        } finally {
            closed.setReadable(true);
        }
    }

    private static void write(Path folder, String text) throws IOException {
        Files.writeString(folder.resolve(".env"), text);
    }
}
