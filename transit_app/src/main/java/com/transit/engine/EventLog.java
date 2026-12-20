package com.transit.engine;

import com.transit.agent.Customer;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Les clients publient en parallèle. Seul le moteur consulte et met à jour l'historique. */
public final class EventLog implements Customer.EventPublisher {

    private static final int HISTORY_LIMIT = 10;

    private final ConcurrentLinkedQueue<Event> pending = new ConcurrentLinkedQueue<>();
    private final ArrayDeque<Event> history = new ArrayDeque<>();

    @Override
    public void publish(long tick, String text) {
        publish(new Event(tick, text));
    }

    public void publish(Event event) {
        pending.offer(event);
    }

    /** Vide la file pendant le bilan et renvoie le nombre total d'événements traités. */
    int drain() {
        int count = 0;
        Event event;
        while ((event = pending.poll()) != null) {
            count++;
            history.addFirst(event);
            if (history.size() > HISTORY_LIMIT) {
                history.removeLast();
            }
        }
        return count;
    }

    List<Event> recentEvents() {
        return List.copyOf(history);
    }
}
