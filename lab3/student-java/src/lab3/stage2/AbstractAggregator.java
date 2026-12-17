package lab3.stage2;

import lab3.*;

import java.time.Duration;
import java.util.*;

public abstract class AbstractAggregator implements Aggregator{

    private final Kit kit;
    private final AirlineRequestLimiter requestLimiter;

    protected AbstractAggregator(Kit kit) {
        this.kit = kit;
        this.requestLimiter = new AirlineRequestLimiter(kit);
    }

    protected final List<PriceKey> collectPriceKeys(Search search) {
        Set<PriceKey> keys = new LinkedHashSet<>();

        for (Search.Route route : search.routes()) {
            for (Flight flight : route.flights()) {
                keys.add(flight.priceKey());
            }
        }

        return List.copyOf(keys);
    }

    protected final Answer buildAnswer(Search search, Map<PriceKey, PriceResult> pricesByKey) {
        List<Answer.RouteResult> results = new ArrayList<>();

        for (Search.Route route : search.routes()) {
            results.add(evaluateRoute(route, pricesByKey));
        }

        return Answer.of(search, results);
    }

    private Answer.RouteResult evaluateRoute(Search.Route route, Map<PriceKey, PriceResult> pricesByKey) {
        int totalPrice = 0;
        boolean missingPrice = false;

        for (Flight flight : route.flights()) {
            PriceResult response = pricesByKey.get(flight.priceKey());

            if (response == null || !response.ok()) {
                missingPrice = true;
                continue;
            }

            int price = response.priceOf(flight.id());

            if (price == -1) {
                return Answer.RouteResult.NO_SEATS;
            }

            totalPrice += price;
        }

        if (missingPrice) {
            return Answer.RouteResult.UNPRICED;
        }

        return Answer.RouteResult.priced(totalPrice);
    }

    protected final PriceResult requestPriceWithRetry(Search search, PriceKey key, long deadlineNanos) throws InterruptedException {

        PriceResult result = requestPrice(search, key, deadlineNanos);

        if (result.kind() == PriceResult.Kind.ERR) {
            return requestPrice(search, key, deadlineNanos);
        }

        return result;
    }

    protected final PriceResult requestPrice(Search search, PriceKey key, long deadlineNanos) throws InterruptedException {

        long remainingNanos = deadlineNanos - System.nanoTime();

        if (!requestLimiter.tryAcquire(key.airline(), remainingNanos)) {
            return PriceResult.TIMEOUT;
        }

        try {
            remainingNanos = deadlineNanos - System.nanoTime();

            if (remainingNanos <= 0) {
                return PriceResult.TIMEOUT;
            }

            return kit.client().get(key, search.id(), Duration.ofNanos(remainingNanos));
        } finally {
            requestLimiter.release(key.airline());
        }
    }
}
