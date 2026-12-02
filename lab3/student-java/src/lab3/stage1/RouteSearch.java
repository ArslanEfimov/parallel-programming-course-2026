package lab3.stage1;

import lab3.Search.Route;

import java.util.List;

public interface RouteSearch {

    RouteSearchResult search(String from, String to, int day, int limit);

    record RouteSearchResult(
            long totalRoutes,
            List<Route> bestRoutes,
            List<Long> routesByWorker
    ) {
        public RouteSearchResult(long totalRoutes, List<Route> bestRoutes){
            this(totalRoutes, bestRoutes, List.of());
        }
    }

}
