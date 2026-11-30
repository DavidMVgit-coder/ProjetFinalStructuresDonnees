package com.transit.metrics;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

import com.transit.model.Time;

/**
 * Race n° 3 : des mises à jour concurrentes des compteurs ne doivent pas se perdre.
 * Échoue avec de simples compteurs {@code long}, passe avec {@code LongAdder}.
 */
class MetricsRaceTest {

    private static final int THREADS = 8;
    private static final int UPDATES_PER_THREAD = 100_000;
    /** Q1 : nombre de fois qu'on rejoue la course au record, et d'attentes par thread à chaque fois. */
    private static final int ROUNDS = 100;
    private static final int WAITS_PER_ROUND = 10_000;

    @Test
    void noLostUpdates() throws Exception {
        Metrics metrics = new Metrics();
        CountDownLatch startGate = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            for (int t = 0; t < THREADS; t++) {
                pool.submit(() -> {
                    startGate.await();
                    for (int i = 0; i < UPDATES_PER_THREAD; i++) {
                        metrics.recordBoarding(2);
                        metrics.recordDelivery(3, 500);
                        metrics.recordBusFare(350);
                        metrics.recordUberFare(900);
                    }
                    return null;
                });
            }
            startGate.countDown();
        }

        long expected = (long) THREADS * UPDATES_PER_THREAD;
        assertEquals(expected, metrics.boarded());
        assertEquals(expected, metrics.delivered());
        assertEquals(expected, metrics.busFares());
        assertEquals(expected * 350, metrics.busRevenueCents());
        assertEquals(expected * 900, metrics.uberRevenueCents());
        assertEquals(500, metrics.averageTripPriceCents(), 1e-9);
        assertEquals(2.0 / Time.TICKS_PER_SIM_MINUTE, metrics.averageWaitMinutes(), 1e-12);
        assertEquals(3.0 / Time.TICKS_PER_SIM_MINUTE, metrics.averageTripMinutes(), 1e-12);
    }

    
    @Test
    void theLongestWaitIsNeverLost() throws Exception {
        long record = 999_999;
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            for (int round = 0; round < ROUNDS; round++) {
                Metrics metrics = new Metrics();
                CyclicBarrier startGate = new CyclicBarrier(THREADS); // tous les threads partent ensemble
                List<Future<?>> tasks = new ArrayList<>();
                for (int t = 0; t < THREADS; t++) {
                    int thread = t;
                    tasks.add(pool.submit(() -> {
                        startGate.await();
                        for (int i = 0; i < WAITS_PER_ROUND; i++) {
                            boolean theRecord = thread == 0 && i == WAITS_PER_ROUND / 2;
                            metrics.recordBoarding(theRecord ? record : i);
                        }
                        return null;
                    }));
                }
                for (Future<?> task : tasks) {
                    task.get(); // attend la fin de la ronde (et relance une éventuelle exception)
                }

                assertEquals(Time.ticksToMinutes(record), metrics.longestWaitMinutes(), 1e-12,
                        "record perdu à la ronde " + round);
            }
        }
    }

    /** Q1, cas limite : 0 avant la première montée, puis le record ne redescend jamais. */
    @Test
    void theLongestWaitStartsAtZeroAndNeverGoesDown() {
        Metrics metrics = new Metrics();
        assertEquals(0.0, metrics.longestWaitMinutes(), 1e-12);

        metrics.recordBoarding(5 * Time.TICKS_PER_SIM_MINUTE);
        metrics.recordBoarding(Time.TICKS_PER_SIM_MINUTE);
        metrics.recordBoarding(0);

        assertEquals(5.0, metrics.longestWaitMinutes(), 1e-12);
    }
}
