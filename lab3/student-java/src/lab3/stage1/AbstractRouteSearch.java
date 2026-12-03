package lab3.stage1;

import lab3.Flight;
import lab3.Schedule;
import lab3.Search.Route;
import lab3.stage1.AirportDepartures.Departure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public abstract class AbstractRouteSearch implements RouteSearch{

    private final Schedule schedule;
    private final DepartureFinder finder;

    protected static final int MINUTES_PER_DAY = 1440;
    protected static final int MAX_FLIGHTS = 3;

    protected static final Comparator<Route> BEST_ROUTE_COMPARATOR = Comparator
            .comparingInt(AbstractRouteSearch::price)
            .thenComparingInt(Route::durationMinutes)
            .thenComparing(AbstractRouteSearch::compareFlightIds);

    protected AbstractRouteSearch(Schedule schedule) {
        this.schedule = schedule;
        this.finder = new DepartureFinder(schedule);
    }

    protected record SearchWork(
            int origin,
            int target,
            List<Departure> firstFlights,
            DepartureFinder flightsToTarget,
            int limit
    ) {}

    protected final SearchWork prepare(String from, String to, int day, int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit must be non-negative");
        }

        int origin = schedule.airportId(from);
        int target = schedule.airportId(to);
        if (origin < 0 || target < 0 || origin == target) {
            return new SearchWork(origin, target, List.of(), finder, limit);
        }

        int dayStart = day * MINUTES_PER_DAY;
        List<Departure> firstFlights = finder.findDepartures(origin, dayStart, dayStart + MINUTES_PER_DAY - 1);

        DepartureFinder flightsToTarget = firstFlights.isEmpty() ? finder : finder.arrivingAt(target);

        return new SearchWork(origin, target, firstFlights, flightsToTarget, limit);
    }

    protected final RouteSearchResult searchRange(SearchWork work, int fromIndex, int toIndex) {
        if (fromIndex == toIndex) {
            return new RouteSearchResult(0, List.of());
        }

        int[] path = new int[MAX_FLIGHTS];
        boolean[] visited = new boolean[schedule.nAirports];
        visited[work.origin()] = true;
        List<Route> bestRoutes = new ArrayList<>();

        long count = 0;
        for (int i = fromIndex; i < toIndex; i++) {
            path[0] = work.firstFlights().get(i).flightId();
            count += searchFromCurrentPath(work, path, 1, visited, 0, bestRoutes);
        }

        return new RouteSearchResult(count, List.copyOf(bestRoutes));
    }

    private long searchFromCurrentPath(SearchWork work, int[] path, int length, boolean[] visited,
            int priceSoFar, List<Route> bestRoutes) {
        int flightId = path[length - 1];
        int airport = schedule.to(flightId);
        if (visited[airport]) {
            return 0;
        }

        int totalPrice = priceSoFar + schedule.price(flightId);
        if (airport == work.target()) {
            keepIfBest(path, length, totalPrice, bestRoutes, work.limit());
            return 1;
        }
        if (length == MAX_FLIGHTS) {
            return 0;
        }

        visited[airport] = true;
        int arrival = schedule.arr(flightId);
        DepartureFinder nextFinder = length == MAX_FLIGHTS - 1 ? work.flightsToTarget() : finder;

        long count = 0;
        for (Departure departure : nextFinder.findDepartures(airport, arrival + 60, arrival + 360)) {
            path[length] = departure.flightId();
            count += searchFromCurrentPath(work, path, length + 1, visited, totalPrice, bestRoutes);
        }

        visited[airport] = false;
        return count;
    }

    private void keepIfBest(int[] path, int length, int totalPrice, List<Route> bestRoutes, int limit) {
        if (limit == 0 || (bestRoutes.size() == limit && totalPrice > price(bestRoutes.getLast()))) {
            return;
        }

        List<Flight> flights = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            flights.add(schedule.flight(path[i]));
        }

        Route candidate = new Route(List.copyOf(flights));
        int position = 0;
        while (position < bestRoutes.size() && BEST_ROUTE_COMPARATOR.compare(bestRoutes.get(position), candidate) <= 0) {
            position++;
        }

        if (position < limit) {
            bestRoutes.add(position, candidate);
            if (bestRoutes.size() > limit) {
                bestRoutes.removeLast();
            }
        }
    }

    public static int price(Route route){
        int total = 0;
        List<Flight> flights = route.flights();
        for (Flight flight : flights) {
            total += flight.basePrice();
        }
        return total;
    }

    private static int compareFlightIds(Route left, Route right) {
        List<Flight> a = left.flights();
        List<Flight> b = right.flights();
        int sharedLength = Math.min(a.size(), b.size());

        for (int i = 0; i < sharedLength; i++) {
            int comparison = Integer.compare(a.get(i).id(), b.get(i).id());
            if (comparison != 0) {
                return comparison;
            }
        }
        return Integer.compare(a.size(), b.size());
    }
}
