package lab3.stage1;

import lab3.Schedule;
import lab3.Search.Route;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;

public class ForkJoinRouteSearch extends AbstractRouteSearch implements AutoCloseable{

    private final ForkJoinPool pool;
    private final int threshold;

    public ForkJoinRouteSearch(Schedule schedule, int threads, int threshold) {
        super(schedule);
        if (threads < 1 || threshold < 1) {
            throw new IllegalArgumentException("threads and threshold must be positive");
        }

        this.pool = new ForkJoinPool(threads);
        this.threshold = threshold;
    }

    @Override
    public RouteSearchResult search(String from, String to, int day, int limit) {
        SearchWork work = prepare(from, to, day, limit);
        int flightCount = work.firstFlights().size();
        if (flightCount == 0) {
            return new RouteSearchResult(0, List.of());
        }
        Map<Long, Long> routesByThread = new ConcurrentHashMap<>();
        RouteSearchResult result = pool.invoke(new SearchTask(work, 0, flightCount, routesByThread));
        List<Long> routesByWorker = List.copyOf(new TreeMap<>(routesByThread).values());

        return new RouteSearchResult(result.totalRoutes(), result.bestRoutes(), routesByWorker);
    }

    private final class SearchTask extends RecursiveTask<RouteSearchResult> {
        private final SearchWork work;
        private final int start;
        private final int end;
        private final Map<Long, Long> routesByThread;

        private SearchTask(SearchWork work, int start, int end, Map<Long, Long> routesByThread) {
            this.work = work;
            this.start = start;
            this.end = end;
            this.routesByThread = routesByThread;
        }

        @Override
        protected RouteSearchResult compute() {
            int size = end - start;
            if (size <= threshold) {
                RouteSearchResult result = searchRange(work, start, end);
                routesByThread.merge(Thread.currentThread().threadId(), result.totalRoutes(), Long::sum);
                return result;
            }

            int middle = start + size / 2;
            SearchTask left = new SearchTask(work, start, middle, routesByThread);
            SearchTask right = new SearchTask(work, middle, end, routesByThread);

            left.fork();
            RouteSearchResult rightResult = right.compute();
            RouteSearchResult leftResult = left.join();

            return merge(leftResult, rightResult, work.limit());

        }
    }

    private static RouteSearchResult merge(RouteSearchResult left, RouteSearchResult right, int limit) {
        List<Route> bestRoutes = new ArrayList<>(left.bestRoutes());
        bestRoutes.addAll(right.bestRoutes());
        bestRoutes.sort(BEST_ROUTE_COMPARATOR);

        int end = Math.min(limit, bestRoutes.size());
        return new RouteSearchResult(left.totalRoutes() + right.totalRoutes(), bestRoutes.subList(0, end));
    }

    @Override
    public void close() {
        pool.close();
    }
}
