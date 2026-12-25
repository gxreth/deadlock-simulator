package deadlocksim.allocator;

import static org.junit.jupiter.api.Assertions.*;

import deadlocksim.scenarios.Scenario;
import deadlocksim.strategies.StrategyType;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ResourceStoresTest {

    private static final Scenario SCENARIO = new Scenario("small", new int[] {2, 1},
            new int[][] {{1, 1}, {2, 1}}, new int[] {1, 2}, List.of(List.of(), List.of()));

    @Test
    void storeStartsWithTheScenariosNumbers() {
        Snapshot state = ResourceStores.create(SCENARIO, StrategyType.NONE).snapshot();
        assertArrayEquals(new int[] {2, 1}, state.available());
        assertArrayEquals(new int[][] {{1, 1}, {2, 1}}, state.maximum());
        assertArrayEquals(new int[][] {{0, 0}, {0, 0}}, state.allocation());
    }

    @Test
    void everyRunGetsItsOwnStore() throws Exception {
        ResourceStore first = ResourceStores.create(SCENARIO, StrategyType.NONE);
        ResourceStore second = ResourceStores.create(SCENARIO, StrategyType.NONE);
        first.request(0, new int[] {1, 1});
        assertArrayEquals(new int[] {2, 1}, second.snapshot().available());
    }

    @Test
    void orderingRefusesALowerNumberedType() throws Exception {
        ResourceStore store = ResourceStores.create(SCENARIO, StrategyType.ORDERING);
        store.request(0, new int[] {0, 1});
        assertThrows(IllegalArgumentException.class, () -> store.request(0, new int[] {1, 0}));
    }

    @Test
    void noneAndDetectAllowAnyOrder() throws Exception {
        for (StrategyType type : List.of(StrategyType.NONE, StrategyType.DETECT)) {
            ResourceStore store = ResourceStores.create(SCENARIO, type);
            store.request(0, new int[] {0, 1});
            store.request(0, new int[] {1, 0});
            assertArrayEquals(new int[] {1, 1}, store.snapshot().allocation()[0]);
        }
    }
}