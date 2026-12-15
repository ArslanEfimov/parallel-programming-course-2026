package lab3.stage1;

import java.util.List;

public record AirportDepartures(int airportId, List<Departure> departures) {

    public record Departure(int flightId){}
}
