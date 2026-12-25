# Deadlock Simulator (Project 53)

## Requirements
JDK 17 or newer and Maven 3.9.

## Build, test and run
    mvn package
    java -jar target/deadlock-simulator-0.1.0.jar        # port 8080
    java -jar target/deadlock-simulator-0.1.0.jar 9000   # another port

    curl http://localhost:8080/health
    curl -X POST http://localhost:8080/simulations -d '{"scenario":"philosophers","strategy":"none"}'

    curl http://localhost:8080/simulations/ID/state
    curl http://localhost:8080/simulations/ID/stats
    curl -X POST http://localhost:8080/simulations/ID/stop
    curl -X POST http://localhost:8080/banker/check -d '{"allocation":[[0,1],[2,0]],"need":[[1,0],[0,1]],"available":[1,1]}'

Run the Banker's check on its own, with no threads:

    java -cp target/deadlock-simulator-0.1.0.jar deadlocksim.strategies.BankerCheck textbook1

Scenarios: philosophers, textbook1. Strategies: none, ordering, banker, detect.
Runs are fake until the real workers are joined in.

## Packages (src/main/java/deadlocksim)
| Package    | Contents                               | Owner                      |
|------------|----------------------------------------|----------------------------|
| allocator  | Shared store of resources              | Stephen                    |
| strategies | None, ordering, Banker                 | Dampare, Emmanuel          |
| detector   | Finding and breaking deadlocks         | Abdul                      |
| process    | Workers and runs                       | Michael                    |
| scenarios  | Built-in and file scenarios            | Michael                    |
| ui         | Console commands and live view         | Richmond                   |
| metrics    | Numbers and comparison                 | Justin                     |
| api        | Web API                                | Gareth                     |

Add tests under src/test/java. Merge only when `mvn package` passes.
