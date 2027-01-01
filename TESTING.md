# Testing

Run every test with `mvn package`. The system tests are in
`src/test/java/deadlocksim/system` and take about 20 seconds.

    mvn test -Dtest=RandomRunsTest
    mvn test -Dtest=SampleScenariosTest

## 1,000 random runs for each strategy (`RandomRunsTest`)

Each run uses real threads and has a 20 second limit, so a stuck run fails instead of
hanging. Twenty runs go at once to save time. All four strategies use seeds 0 to 999.

| Strategy | What must be true                                        | Result                       |
|----------|----------------------------------------------------------|------------------------------|
| None     | Some runs deadlock, which shows the seeds are hard enough | 95 to 110 of 1,000 deadlocked |
| Ordering | Every run finishes                                       | 1,000 finished               |
| Banker   | Every run finishes                                       | 1,000 finished               |
| Detect   | Every run finishes, and not every worker is stopped      | 1,000 finished               |

These results are from four repeats on one machine. Detect found 142 to 148 deadlocks
and stopped 174 to 182 workers each time. The None and Detect numbers change a little
because thread timing changes.

After every run the test also checks that all threads ended, every resource came back
and no worker was rejected.

If a run fails, the message names its seed. `RandomScenarioLoader.generate(seed)` builds
the same scenario again.

## Sample scenarios, start to finish (`SampleScenariosTest`)

- Console: philosophers with None reports `P0 -> P1 -> P2 -> P3 -> P4 -> P0`.
- Console: textbook1 with Banker prints P1, P3, P4, P0, P2 and finishes.
- Console: a wrong strategy and a missing file give a message, and the console carries on.
- Both scenarios finish with Ordering, Banker and Detect.
- Web API: philosophers with None shows all five waiting, and stop frees every fork.

## Do the tests catch bugs?

Each bug below was added on purpose, and `RandomRunsTest` failed each time.

| Bug added                           | Test that failed         |
|-------------------------------------|--------------------------|
| Banker grants like None             | `bankerNeverDeadlocks`   |
| Workers ignore the resource order   | `orderingNeverDeadlocks` |
| The detector never stops a worker   | `detectAlwaysRecovers`   |

## Known problems

| # | Problem | How to see it | Suggested owner |
|---|---------|---------------|-----------------|
| 1 | With None, the deadlock is printed but the count stays 0 | `run philosophers --strategy none`, wait, press Enter: "Deadlocks found: 0". The API stats also show `deadlocksFound: 0` | Dampare and Michael |
| 2 | Random scenarios cannot be started | `run random:5 --strategy none` says "cannot read scenario file". The console, API and CompareApp use `FileScenarioLoader`, not `RandomScenarioLoader` | Richmond, Gareth and Justin |
| 3 | Philosophers only works with 5 | `run philosophers --n 6 --strategy none` is refused | Richmond and Michael |
