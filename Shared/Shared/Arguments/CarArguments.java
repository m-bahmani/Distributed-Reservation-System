package Shared.Arguments;
import java.io.Serializable;

public class CarArguments implements Serializable {
    private String location = null;
    private int numCars = -1;
    private int carPrice = -1;

    public CarArguments(String location, int numCars, int carPrice) {
        this.location = location;
        this.numCars = numCars;
        this.carPrice = carPrice;
    }

    public CarArguments(String location) {
        this.location = location;
    }

    public String getLocation() {
        return location;
    }

    public int getNumCars() {
        return numCars;
    }

    public int getCarPrice() {
        return carPrice;
    }
}
