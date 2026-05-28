package Shared.Arguments;
import java.io.Serializable;
import java.util.Vector;

public class FlightArguments implements Serializable {
    private Vector<Integer> flightNumList = null;
    private int flightNum = -1;
    private int flightSeats = -1;
    private int flightPrice = -1;

    // Single Flight
    public FlightArguments(int flightNum, int flightSeats, int flightPrice) {
        this.flightNum = flightNum;
        this.flightSeats = flightSeats;
        this.flightPrice = flightPrice;
    }

    // Multiple Flights (Bundle)
    public FlightArguments(Vector<Integer> flightNumList) {
        this.flightNumList = flightNumList;
    }

    public FlightArguments(int flightNum) {
        this.flightNum = flightNum;
    }

    public int getFlightNum() {
        return flightNum;
    }

    public Vector<Integer> getflightNumList() {
        return flightNumList;
    }    

    public int getFlightSeats() {
        return flightSeats;
    }

    public int getFlightPrice() {
        return flightPrice;
    }
}
