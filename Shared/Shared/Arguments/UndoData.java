package Shared.Arguments;

import Shared.*;

import java.util.HashMap;
import java.util.Set;

public class UndoData {
    public int oldPrice;
    public String key; 
    public String location; 
    public TCPClientInterface client;
    public Object customer;
    // public HashMap<String, Object> reservations;
    // public HashMap<String, Integer> reservedCount;

    public UndoData(String key, String location, TCPClientInterface client, int oldPrice) {
        this.key = key;
        this.location = location;
        this.client = client;
        this.oldPrice = oldPrice;
    }

    // public UndoData(HashMap<String, Object> reservations) {
    //     this.reservations = reservations;
    // }

    public UndoData(Object customer) {
        this.customer = customer;
    }
}
