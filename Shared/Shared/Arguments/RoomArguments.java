package Shared.Arguments;
import java.io.Serializable;

public class RoomArguments implements Serializable {
    private String location = null;
    private int numRooms = -1;
    private int roomPrice = -1;

    public RoomArguments(String location, int numRooms, int roomPrice) {
        this.location = location;
        this.numRooms = numRooms;
        this.roomPrice = roomPrice;
    }

    public RoomArguments(String location) {
        this.location = location;
    }

    public String getLocation() {
        return location;
    }

    public int getNumRooms() {
        return numRooms;
    }

    public int getRoomPrice() {
        return roomPrice;
    }
}
