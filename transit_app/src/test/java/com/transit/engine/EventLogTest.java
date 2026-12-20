package com.transit.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventLogTest {

    private static final int THREADS = 8;
    private static final int EVENTS_PER_THREAD = 10_000;
    private static final int HISTORY_LIMIT = 10;

    private final EventLog log = new EventLog();

    @Test
    void noEventsAreLostWhenCustomersPublishInParallel() throws Exception {
        CyclicBarrier start = new CyclicBarrier(THREADS);
        List<Future<?>> tasks = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            for (int id = 0; id < THREADS; id++) {
                String client = "Client " + id;
                tasks.add(pool.submit(() -> {
                    start.await();
                    for (int tick = 0; tick < EVENTS_PER_THREAD; tick++) {
                        log.publish(new Event(tick, client));
                    }
                    return null;
                }));
            }
            for (Future<?> task : tasks) {
                task.get();
            }
        }

        assertEquals(THREADS * EVENTS_PER_THREAD, log.drain());
        assertEquals(HISTORY_LIMIT, log.recentEvents().size());
        assertEquals(0, log.drain());
    }

    @Test
    void historyKeepsTheTenMostRecentEventsAcrossTicksInNewestFirstOrder() {
        for (int tick = 1; tick <= HISTORY_LIMIT; tick++) {
            log.publish(tick, "Montée");
        }
        log.drain();
        log.publish(HISTORY_LIMIT + 1, "Arrivée");
        assertEquals(1, log.drain());

        List<Event> history = log.recentEvents();
        assertEquals(HISTORY_LIMIT, history.size());
        assertEquals(new Event(HISTORY_LIMIT + 1, "Arrivée"), history.getFirst());
        for (int i = 1; i < HISTORY_LIMIT; i++) {
            assertEquals(new Event(HISTORY_LIMIT + 1 - i, "Montée"), history.get(i));
        }
    }

    @Test
    void drainingAnEmptyQueuePreservesTheHistory() {
        assertEquals(0, log.drain());
        assertTrue(log.recentEvents().isEmpty());

        Event arrival = new Event(1, "Client 1 arrive à destination");
        log.publish(arrival);
        log.drain();
        assertEquals(0, log.drain());
        assertEquals(List.of(arrival), log.recentEvents());
    }

    @Test
    void previouslyPublishedHistoryIsImmutableAndIndependentOfLaterEvents() {
        Event boarding = new Event(1, "Client 2 monte dans un Uber");
        log.publish(boarding);
        log.drain();
        List<Event> previous = log.recentEvents();

        log.publish(2, "Client 2 arrive à destination");
        log.drain();

        assertEquals(List.of(boarding), previous);
        assertThrows(UnsupportedOperationException.class, previous::clear);
    }
}
