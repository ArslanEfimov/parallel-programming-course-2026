package lab3.stage1;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lab3.stage1.RouteSearch.RouteSearchResult;

import lab3.Schedule;

public final class Stage1Main {
    private static final Map<String, String> DEFAULTS = Map.of(
            "--mode", "check",
            "--data", "../data",
            "--select", "",
            "--limit", "10",
            "--warmup", "2",
            "--runs", "5",
            "--threshold", "4",
            "--impl", "seq",
            "--threads", Integer.toString(Runtime.getRuntime().availableProcessors()));

    private record SearchRequest(int number, String from, String to, int day) {
        static SearchRequest parse(int number, String line) {
            String[] fields = line.strip().split("\\s+");
            if (fields.length != 3) {
                throw new IllegalArgumentException("Expected FROM TO DAY in Q" + number);
            }
            return new SearchRequest(number, fields[0], fields[1], Integer.parseInt(fields[2]));
        }

        RouteSearchResult search(RouteSearch searcher, int limit) {
            return searcher.search(from, to, day, limit);
        }
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> options = parseOptions(args);
        String mode = options.get("--mode");
        if (!Set.of("check", "bench", "workers").contains(mode)) {
            throw new IllegalArgumentException("--mode must be check, bench or workers");
        }

        int limit = Integer.parseInt(options.get("--limit"));
        int warmup = Integer.parseInt(options.get("--warmup"));
        int runs = Integer.parseInt(options.get("--runs"));
        if (limit < 0 || warmup < 0 || runs < 1) {
            throw new IllegalArgumentException("Use --limit >= 0, --warmup >= 0 and --runs >= 1");
        }

        Path data = Path.of(options.get("--data"));
        List<SearchRequest> requests = readRequests(data.resolve("queries.txt"));
        String selection = options.get("--select");
        if (selection.isBlank()) {
            selection = switch (mode) {
                case "bench" -> "1,2,6,11";
                case "workers" -> "1";
                default -> "";
            };
        }
        Set<Integer> selected = parseSelection(selection, requests.size());

        Schedule schedule = Schedule.open(data.resolve("schedule.bin"));
        int processors = Runtime.getRuntime().availableProcessors();
        String implementation = options.get("--impl");
        int threads = implementation.equals("seq") ? 1 : Integer.parseInt(options.get("--threads"));
        int threshold = implementation.equals("forkjoin") ? Integer.parseInt(options.get("--threshold")) : 0;

        RouteSearch searcher = switch (implementation) {
            case "seq" -> new SequentialRouteSearch(schedule);
            case "manual" -> new ManualParallelRouteSearch(schedule, threads);
            case "forkjoin" -> new ForkJoinRouteSearch(schedule, threads, threshold);
            default -> throw new IllegalArgumentException("--impl must be seq, manual or forkjoin");
        };

        if (mode.equals("bench")) {
            System.out.println("implementation,query,processors,threads,threshold,warmup,runs,limit,median_ms,count");
        } else if (mode.equals("workers")) {
            System.out.println("implementation,query,worker,routes");
        }

        for (SearchRequest request : requests) {
            if (!selected.isEmpty() && !selected.contains(request.number())) {
                continue;
            }

            switch (mode) {
                case "bench" -> benchmark(searcher, implementation, threads, threshold, request, limit, warmup, runs, processors);
                case "workers" -> printWorkerCounts(searcher, implementation, request, limit);
                default -> printAnswer(searcher, request, limit);
            }
        }
    }

    private static Map<String, String> parseOptions(String[] args) {
        Map<String, String> options = new HashMap<>(DEFAULTS);
        for (int i = 0; i < args.length; i += 2) {
            String option = args[i];
            if (!DEFAULTS.containsKey(option) || i + 1 == args.length) {
                throw new IllegalArgumentException("Unknown option or missing value: " + option);
            }
            options.put(option, args[i + 1]);
        }
        return options;
    }

    private static List<SearchRequest> readRequests(Path file) throws Exception {
        List<SearchRequest> requests = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            if (!line.isBlank()) {
                requests.add(SearchRequest.parse(requests.size() + 1, line));
            }
        }
        return requests;
    }

    private static Set<Integer> parseSelection(String selection, int queryCount) {
        Set<Integer> numbers = new HashSet<>();
        if (!selection.isBlank()) {
            for (String value : selection.split(",", -1)) {
                int number = Integer.parseInt(value.strip());
                if (number < 1 || number > queryCount) {
                    throw new IllegalArgumentException("Unknown query: Q" + number);
                }
                numbers.add(number);
            }
        }
        return numbers;
    }

    private static void printAnswer(RouteSearch searcher, SearchRequest request, int limit) {
        long start = System.nanoTime();
        var result = request.search(searcher, limit);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        System.out.printf("Q%d %s %s %d count=%d ms=%d%n", request.number(),
                request.from(), request.to(), request.day(), result.totalRoutes(), elapsedMs);

        for (var route : result.bestRoutes()) {
            String ids = route.flights().stream()
                    .map(flight -> Integer.toString(flight.id()))
                    .collect(Collectors.joining("-"));

            System.out.printf("  %d %d %s%n", AbstractRouteSearch.price(route), route.durationMinutes(), ids);
        }
    }

    private static void benchmark(RouteSearch searcher, String implementation, int threads, int threshold, SearchRequest request, int limit,
                                  int warmup, int runs, int processors) {
        for (int i = 0; i < warmup; i++) {
            request.search(searcher, limit);
        }

        long count = 0;
        long[] samples = new long[runs];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            var result = request.search(searcher, limit);
            samples[i] = System.nanoTime() - start;
            count = result.totalRoutes();
        }

        Arrays.sort(samples);
        double medianMs = (samples[(runs - 1) / 2] + samples[runs / 2]) / 2_000_000.0;
        String thresholdField = threshold > 0 ? Integer.toString(threshold) : "";
        System.out.printf(Locale.ROOT, "%s,Q%d,%d,%d,%s,%d,%d,%d,%.3f,%d%n",
                implementation, request.number(), processors, threads, thresholdField,
                warmup, runs, limit, medianMs, count);
    }

    private static void printWorkerCounts(RouteSearch searcher, String implementation, SearchRequest request, int limit) {
        RouteSearchResult result = request.search(searcher, limit);

        List<Long> routesByWorker = implementation.equals("seq")
                ? List.of(result.totalRoutes())
                : result.routesByWorker();

        for (int worker = 0; worker < routesByWorker.size(); worker++) {
            System.out.printf(Locale.ROOT, "%s,Q%d,%d,%d%n", implementation, request.number(), worker, routesByWorker.get(worker));
        }
    }
}
