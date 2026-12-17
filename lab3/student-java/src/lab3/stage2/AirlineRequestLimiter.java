package lab3.stage2;

import lab3.Kit;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public final class AirlineRequestLimiter {

    private final Map<String, Semaphore> permitsByAirline;

    public AirlineRequestLimiter(Kit kit) {
        Map<String, Semaphore> permits = new HashMap<>();

        for (var entry : kit.limits().entrySet()) {
            permits.put(entry.getKey(), new Semaphore(entry.getValue(), true));
        }

        this.permitsByAirline = Map.copyOf(permits);
    }

    public boolean tryAcquire(String airline, long timeoutNanos) throws InterruptedException {
        if (timeoutNanos <= 0) {
            return false;
        }

        return permitsByAirline.get(airline).tryAcquire(timeoutNanos, TimeUnit.NANOSECONDS);
    }

    public void release(String airline) {
        permitsByAirline.get(airline).release();
    }

}
