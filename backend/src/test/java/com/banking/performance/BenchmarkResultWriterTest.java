package com.banking.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkResultWriterTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void appendsMachineReadableAndHumanReadableResultsWithoutPlaceholderRows()
            throws IOException {
        BenchmarkResultWriter writer =
                new BenchmarkResultWriter(temporaryDirectory, new ObjectMapper());
        writer.append(result("run-one", 1, 100.0));
        writer.append(result("run-five", 5, 250.0));

        var json = new ObjectMapper().readTree(
                temporaryDirectory.resolve("benchmark-results.json").toFile());
        String[] csvLines = Files.readAllLines(
                temporaryDirectory.resolve("benchmark-results.csv")).toArray(String[]::new);
        String analysis = Files.readString(
                temporaryDirectory.resolve("performance-analysis.md"));

        assertEquals(2, json.size());
        assertEquals(3, csvLines.length);
        assertEquals(csvLines[0].split(",").length, csvLines[1].split(",").length);
        assertTrue(analysis.contains("run-one"));
        assertTrue(analysis.contains("run-five"));
        assertTrue(analysis.contains("2.500")); // 250 / 100 successful-TPS speedup.
        assertFalsePlaceholderNumbers(analysis);
    }

    @Test
    void writesIncompleteRunWithoutLatencySamplesAsBlankMetrics() throws IOException {
        BenchmarkResultWriter writer =
                new BenchmarkResultWriter(temporaryDirectory, new ObjectMapper());
        writer.append(result("incomplete-run", 1, 0, false));

        String[] csvLines = Files.readAllLines(
                temporaryDirectory.resolve("benchmark-results.csv")).toArray(String[]::new);
        String[] columns = csvLines[1].split(",", -1);
        String[] headers = csvLines[0].split(",", -1);

        assertEquals(headers.length, columns.length);
        assertEquals("", columns[indexOf(headers, "averageLatencyMs")]);
        assertEquals("", columns[indexOf(headers, "averageWorkerDurationMs")]);
        assertTrue(Files.readString(
                temporaryDirectory.resolve("performance-analysis.md"))
                .contains("incomplete-run"));
    }

    private BenchmarkRunResult result(String runId, int workers, double successfulTps) {
        return result(runId, workers, successfulTps, true);
    }

    private BenchmarkRunResult result(
            String runId,
            int workers,
            double successfulTps,
            boolean includeLatency) {
        LatencyStatistics latency = includeLatency
                ? new LatencyStatistics(100, 10, 1, 20, 8, 18, 19)
                : null;
        DatabaseCounterSnapshot available = new DatabaseCounterSnapshot(
                true,
                null,
                Map.of(
                        "Innodb_row_lock_waits", 0L,
                        "Innodb_row_lock_time", 0L,
                        "Innodb_deadlocks", 0L));
        return new BenchmarkRunResult(
                runId,
                "BENCH-0123456789ab-",
                includeLatency ? "PASSED" : "INCOMPLETE",
                includeLatency ? "" : "Client workload stopped before requests began",
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:10Z",
                "17",
                "8.4.6",
                "banking_test_db",
                workers,
                40,
                100,
                100,
                42,
                "a".repeat(64),
                500,
                1_000,
                "100000.00",
                40,
                30,
                30,
                20,
                30,
                8,
                2_000_000_000L,
                100,
                10,
                10_000,
                200,
                100,
                100,
                new BenchmarkOutcomeCounts(100, 0, 0, 0, 0, 0),
                100,
                100,
                0,
                0,
                0,
                100,
                0,
                100,
                100,
                100,
                0,
                successfulTps,
                successfulTps,
                latency,
                latency,
                10,
                30_000,
                new PoolObservations(5, 10, 0, 100),
                available,
                available,
                available,
                true,
                new BigDecimal("1000.00"),
                new BigDecimal("1000.00"),
                0,
                0);
    }

    private int indexOf(String[] values, String expected) {
        for (int index = 0; index < values.length; index++) {
            if (values[index].equals(expected)) {
                return index;
            }
        }
        throw new AssertionError("Missing CSV column: " + expected);
    }

    private void assertFalsePlaceholderNumbers(String analysis) {
        assertTrue(!analysis.contains("TBD"));
        assertTrue(!analysis.contains("PLACEHOLDER"));
    }
}
