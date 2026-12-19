package com.transit.agent;

import com.transit.trip.UberRide;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Les clients qui attendent un Uber pendant ce tick et que personne n'a encore réservés.
 *
 * <p>Le moteur prépare les demandes avant la phase parallèle des Uber. Les Uber consultent
 * la liste par distance ou réservent à tour de rôle en tête de la file FIFO.
 */
public final class UberRequests {

    private final boolean fifo;
    private final ArrayDeque<Customer> queue = new ArrayDeque<>();
    private List<Customer> open = List.of();

    public UberRequests() {
        this(false);
    }

    public UberRequests(boolean fifo) {
        this.fifo = fifo;
    }

    boolean usesFifo() {
        return fifo;
    }

    // FAIT Q6 (★★) : stratégie « premier arrivé, premier servi » avec une file (ArrayDeque) — voir docs/QUESTIONS.md
    public void refresh(List<Customer> customers) {
        List<Customer> requests = new ArrayList<>();
        for (Customer c : customers) {
            if (c.state() == Customer.State.WAITING && c.currentRide() instanceof UberRide) {
                requests.add(c);
            }
        }
        if (fifo) {
            queue.clear();
            requests.sort(Comparator.comparingLong(Customer::waitingSince));
            requests.forEach(queue::addLast);
        }
        open = requests;
    }

    /** Un seul Uber à la fois retire et réserve la plus ancienne demande encore disponible. */
    synchronized Customer claimOldest() {
        Customer candidate;
        while ((candidate = queue.pollFirst()) != null) {
            if (candidate.tryClaim()) {
                return candidate;
            }
        }
        return null;
    }

    public List<Customer> open() {
        return open;
    }
}
