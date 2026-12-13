package com.banking.performance;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class HikariPoolSampler implements AutoCloseable {

    private final HikariDataSource dataSource;
    private final AtomicInteger maximumActive = new AtomicInteger();
    private final AtomicInteger maximumTotal = new AtomicInteger();
    private final AtomicInteger maximumWaiters = new AtomicInteger();
    private final AtomicLong samples = new AtomicLong();
    private final ScheduledExecutorService sampler;

    public HikariPoolSampler(HikariDataSource dataSource) {
        this.dataSource = dataSource;
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task, "benchmark-pool-sampler");
            thread.setDaemon(true);
            return thread;
        };
        sampler = Executors.newSingleThreadScheduledExecutor(factory);
    }

    public void start() {
        sample();
        sampler.scheduleAtFixedRate(this::sample, 50, 50, TimeUnit.MILLISECONDS);
    }

    public PoolObservations stopAndSnapshot() {
        sample();
        sampler.shutdownNow();
        try {
            if (!sampler.awaitTermination(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Pool sampler did not stop");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while stopping pool sampler", exception);
        }
        return new PoolObservations(
                maximumActive.get(),
                maximumTotal.get(),
                maximumWaiters.get(),
                samples.get());
    }

    @Override
    public void close() {
        sampler.shutdownNow();
    }

    private void sample() {
        HikariPoolMXBean pool = dataSource.getHikariPoolMXBean();
        if (pool == null) {
            return;
        }
        updateMaximum(maximumActive, pool.getActiveConnections());
        updateMaximum(maximumTotal, pool.getTotalConnections());
        updateMaximum(maximumWaiters, pool.getThreadsAwaitingConnection());
        samples.incrementAndGet();
    }

    private void updateMaximum(AtomicInteger maximum, int value) {
        maximum.accumulateAndGet(value, Math::max);
    }
}
