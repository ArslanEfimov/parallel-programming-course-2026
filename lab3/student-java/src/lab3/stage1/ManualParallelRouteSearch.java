package lab3.stage1;

import lab3.Schedule;
import lab3.Search.Route;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

public class ManualParallelRouteSearch extends AbstractRouteSearch{

    private final int threadsCount;

    public ManualParallelRouteSearch(Schedule schedule, int threadsCount) {
        super(schedule);
        if (threadsCount < 1) {
            throw new IllegalArgumentException("threads must be positive");
        }
        this.threadsCount = threadsCount;
    }

    @Override
    public RouteSearchResult search(String from, String to, int day, int limit) {
        SearchWork work = prepare(from, to, day, limit);
        int flightCount = work.firstFlights().size();
        if (flightCount == 0) {
            return new RouteSearchResult(0, List.of());
        }

        int workerCount = Math.min(threadsCount, flightCount);
        List<FutureTask<RouteSearchResult>> tasks = new ArrayList<>(workerCount);

        for (int worker = 0; worker < workerCount; worker++) {
            int start = (int) ((long) worker * flightCount / workerCount);
            int end = (int) ((long) (worker + 1) * flightCount / workerCount);

            var task = new FutureTask<>(() -> searchRange(work, start, end));
            tasks.add(task);
            new Thread(task).start();
        }

        long count = 0;
        List<Route> bestRoutes = new ArrayList<>();
        List<Long> routesByWorker = new ArrayList<>(workerCount);
        for(var task : tasks){
            try {
                RouteSearchResult searchResult = task.get();
                count += searchResult.totalRoutes();
                bestRoutes.addAll(searchResult.bestRoutes());
                routesByWorker.add(searchResult.totalRoutes());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Route search was interrupted", e);
            } catch (ExecutionException e) {
                throw new IllegalStateException("A route search worker failed", e);
            }
        }

        bestRoutes.sort(BEST_ROUTE_COMPARATOR);
        int end = Math.min(limit, bestRoutes.size());

        return new RouteSearchResult(count, bestRoutes.subList(0, end), List.copyOf(routesByWorker));
    }
}
