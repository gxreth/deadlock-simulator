package deadlocksim.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import deadlocksim.strategies.StrategyType;
import org.junit.jupiter.api.Test;

class CommandParserTest {

    @Test
    void goodCommandIsRead() {
        assertEquals(new Command("philosophers", StrategyType.NONE),
                CommandParser.parse("run philosophers --n 5 --strategy none"));
    }

    @Test
    void badCommandsAreRejected() {
        String[] lines = {"", "walk", "run", "run philosophers", "run philosophers --strategy",
            "run philosophers --strategy magic", "run philosophers --n 9 --strategy none",
            "run textbook1 --speed 2"};
        for (String line : lines) {
            assertThrows(IllegalArgumentException.class, () -> CommandParser.parse(line), line);
        }
    }
}
