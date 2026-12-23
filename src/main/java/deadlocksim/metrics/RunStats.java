package deadlocksim.metrics;

public record RunStats(double throughput, double averageWaitMillis,
                       int deadlocksFound, int workersStopped) {
}
