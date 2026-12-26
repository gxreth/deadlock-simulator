package deadlocksim.scenarios;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class FileScenarioLoaderTest {

    private final FileScenarioLoader loader = new FileScenarioLoader();

    private static String fileWith(String text) throws IOException {
        Path file = Files.createTempFile("scenario", ".txt");
        file.toFile().deleteOnExit();
        Files.writeString(file, text);
        return file.toString();
    }

    @Test
    void readsTheSampleFile() {
        Scenario scenario = loader.load("scenarios/two-printers.txt");

        assertArrayEquals(new int[] {1, 1}, scenario.totals());
        assertEquals(2, scenario.steps().size());
        assertEquals(4, scenario.steps().get(0).size());
    }

    @Test
    void stillLoadsBuiltInScenarios() {
        assertEquals(5, loader.load("textbook1").steps().size());
    }

    @Test
    void rejectsRequestAboveMaximumClaim() throws IOException {
        String file = fileWith("resources 3\nprocess 1 max 1\nrequest 2\n");

        assertThrows(IllegalArgumentException.class, () -> loader.load(file));
    }

    @Test
    void rejectsReturningMoreThanHeld() throws IOException {
        String file = fileWith("resources 3\nprocess 1 max 1\nrelease 1\n");

        assertThrows(IllegalArgumentException.class, () -> loader.load(file));
    }

    @Test
    void rejectsAMissingFile() {
        assertThrows(IllegalArgumentException.class, () -> loader.load("no-such-file.txt"));
    }
}