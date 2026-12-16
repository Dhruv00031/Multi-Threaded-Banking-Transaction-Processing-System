package com.banking.service;

import com.banking.exception.BenchmarkEvidenceUnavailableException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BenchmarkEvidenceServiceTest {

    @Test
    void selectsOfficialComparableRunsAndCalculatesScalingMetricsFromEvidence() {
        BenchmarkEvidenceService service = new BenchmarkEvidenceService(
                new ObjectMapper(),
                new DefaultResourceLoader());

        var dashboard = service.getDashboard();

        assertEquals("docs/performance/benchmark-results.json", dashboard.evidenceSource());
        assertEquals(200_000, dashboard.totalMeasuredOperations());
        assertEquals(200_000, dashboard.successfulTransactions());
        assertEquals(100.0, dashboard.successRatePercent());
        assertEquals(4, dashboard.runs().size());
        assertEquals(1, dashboard.runs().get(0).workerCount());
        assertEquals(5, dashboard.runs().get(1).workerCount());
        assertEquals(10, dashboard.runs().get(2).workerCount());
        assertEquals(20, dashboard.runs().get(3).workerCount());
        assertEquals(205.53752651397608,
                dashboard.runs().get(2).successfulTransactionsPerSecond());
        assertEquals(205.53752651397608 / 142.1152428193545,
                dashboard.runs().get(2).speedup());
        assertEquals(dashboard.runs().get(2).speedup() / 10 * 100,
                dashboard.runs().get(2).parallelEfficiencyPercent());
        assertEquals(313, dashboard.runs().get(2).additionalRowLockWaits());
        assertEquals(7_333, dashboard.runs().get(2).additionalRowLockWaitTimeMilliseconds());
        assertEquals(0, dashboard.accountBalanceMismatchCount());
    }

    @Test
    void missingEvidenceReturnsAnExplicitUnavailableError() {
        ResourceLoader loader = mock(ResourceLoader.class);
        when(loader.getResource("classpath:benchmark/benchmark-results.json"))
                .thenReturn(new ClassPathResource("benchmark/does-not-exist.json"));
        BenchmarkEvidenceService service = new BenchmarkEvidenceService(new ObjectMapper(), loader);

        assertThrows(BenchmarkEvidenceUnavailableException.class, service::getDashboard);
    }

    @Test
    void malformedOrIncompatibleEvidenceDoesNotProduceSuccessShapedFallbackData() {
        assertThrows(BenchmarkEvidenceUnavailableException.class,
                () -> serviceFor("{\"not\":\"an array\"}").getDashboard());
        assertThrows(BenchmarkEvidenceUnavailableException.class,
                () -> serviceFor("[{\"incomplete\":true}]").getDashboard());
        assertThrows(BenchmarkEvidenceUnavailableException.class,
                () -> serviceFor("[]").getDashboard());
    }

    private BenchmarkEvidenceService serviceFor(String json) {
        ResourceLoader loader = mock(ResourceLoader.class);
        Resource resource = new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8));
        when(loader.getResource("classpath:benchmark/benchmark-results.json")).thenReturn(resource);
        return new BenchmarkEvidenceService(new ObjectMapper(), loader);
    }
}
