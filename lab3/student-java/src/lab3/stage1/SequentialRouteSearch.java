package lab3.stage1;

import lab3.Schedule;


public final class SequentialRouteSearch extends AbstractRouteSearch{

    public SequentialRouteSearch(Schedule schedule) {
        super(schedule);
    }

    @Override
    public RouteSearchResult search(String from, String to, int day, int limit) {
        SearchWork work = prepare(from, to, day, limit);
        return searchRange(work, 0, work.firstFlights().size());
    }
}
