package com.transit.agent;

import com.transit.metrics.Metrics;
import com.transit.trip.Fares;
import com.transit.trip.UberRide;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UberRequestsTest {

    private static final Fares FARES = new Fares(350, 300, 60);
    private final UberRequests requests = new UberRequests(true);

    private static Customer customer(int id, long waitingSince) {
        return new Customer(id, List.of(new UberRide(4, 0)), waitingSince, new BusStops(), new Metrics(), FARES);
    }

    @Test
    void fifoClaimsThreeCustomersInArrivalOrderEvenWhenTheListIsShuffled() {
        Customer first = customer(2, 10);
        Customer second = customer(3, 20);
        Customer third = customer(1, 30);
        requests.refresh(List.of(third, first, second));

        assertSame(first, requests.claimOldest());
        assertSame(second, requests.claimOldest());
        assertSame(third, requests.claimOldest());
        assertNull(requests.claimOldest());
    }

    @Test
    void refreshingWithNoCustomersClearsThePreviousQueue() {
        requests.refresh(List.of(customer(1, 10)));
        requests.refresh(List.of());

        assertNull(requests.claimOldest());
    }

    @Test
    void fifoSkipsACustomerClaimedAfterRefresh() {
        Customer first = customer(1, 10);
        Customer second = customer(2, 20);
        requests.refresh(List.of(first, second));
        assertTrue(first.tryClaim());

        assertSame(second, requests.claimOldest());
        assertEquals(Customer.State.ASSIGNED, second.state());
    }

    @Test
    void parallelClaimsReserveEachCustomerExactlyOnce() {
        List<Customer> customers = IntStream.range(0, 100).mapToObj(i -> customer(i, i)).toList();
        requests.refresh(customers);

        List<Customer> claimed = IntStream.range(0, customers.size()).parallel()
                .mapToObj(i -> requests.claimOldest()).toList();

        assertEquals(Set.copyOf(customers), Set.copyOf(claimed));
        assertTrue(customers.stream().allMatch(c -> c.state() == Customer.State.ASSIGNED));
        assertNull(requests.claimOldest());
    }
}
