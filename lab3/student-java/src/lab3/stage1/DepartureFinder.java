package lab3.stage1;

import lab3.Schedule;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lab3.stage1.AirportDepartures.Departure;

public class DepartureFinder {

    private final Schedule schedule;
    private final List<AirportDepartures> departuresByAirport;

    public DepartureFinder(Schedule schedule) {
        this.schedule = schedule;
        this.departuresByAirport = new ArrayList<>(schedule.nAirports);

        for (int airportId = 0; airportId < schedule.nAirports; airportId++) {
            departuresByAirport.add(new AirportDepartures(airportId, new ArrayList<>()));
        }

        for (int flightId = 0; flightId < schedule.nFlights; flightId++) {
            int airportId = schedule.from(flightId);
            AirportDepartures airportDepartures = departuresByAirport.get(airportId);
            airportDepartures.departures().add(new Departure(flightId));
        }

        Comparator<Departure> byDepartureTime = Comparator.comparingInt(
                departure -> schedule.dep(departure.flightId()));

        for (AirportDepartures airportDepartures : departuresByAirport) {
            airportDepartures.departures().sort(byDepartureTime);
        }
    }

    private DepartureFinder(Schedule schedule, List<AirportDepartures> departuresByAirport) {
        this.schedule = schedule;
        this.departuresByAirport = departuresByAirport;
    }

    public List<Departure> findDepartures(int airportId, int earliestMinute, int latestMinute) {
        if (earliestMinute > latestMinute) {
            return List.of();
        }

        List<Departure> departures = departuresByAirport.get(airportId).departures();
        int start = firstPositionAtOrAfter(departures, earliestMinute);
        int end = firstPositionAtOrAfter(departures, latestMinute + 1);

        return departures.subList(start, end);
    }

    public DepartureFinder arrivingAt(int targetAirportId) {
        List<AirportDepartures> matchingByAirport = new ArrayList<>(departuresByAirport.size());

        for (AirportDepartures airport : departuresByAirport) {
            List<Departure> matching = new ArrayList<>();
            for (Departure departure : airport.departures()) {
                if (schedule.to(departure.flightId()) == targetAirportId) {
                    matching.add(departure);
                }
            }
            matchingByAirport.add(new AirportDepartures(airport.airportId(), matching));
        }

        return new DepartureFinder(schedule, matchingByAirport);
    }

    private int firstPositionAtOrAfter(List<Departure> departures, int minute) {
        int left = 0;
        int right = departures.size();

        while (left < right) {
            int middle = left + (right - left) / 2;
            Departure departure = departures.get(middle);
            int departureMinute = schedule.dep(departure.flightId());

            if (departureMinute < minute) {
                left = middle + 1;
            } else {
                right = middle;
            }
        }

        return left;
    }
}
