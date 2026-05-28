package Shared.Arguments;
import java.io.Serializable;

import Shared.Arguments.*;

public class TCPCommand<T> implements Serializable {
    private String commandName;
    private int xid;
    private FlightArguments flightArgs;
    private CarArguments carArgs;
    private RoomArguments roomArgs;
    private int customerId = -1;
    private UndoData undoData;

    public TCPCommand(String commandName, int xid, FlightArguments flightArgs, CarArguments carArgs, RoomArguments roomArgs, int customerId) {
        this.commandName = commandName;
        this.xid = xid;
        this.flightArgs = flightArgs;
        this.carArgs = carArgs;
        this.roomArgs = roomArgs;
        this.customerId = customerId;
    }

    public TCPCommand(String commandName, int xid, FlightArguments flightArgs) {
        this.commandName = commandName;
        this.xid = xid;
        this.flightArgs = flightArgs;
    }

    public TCPCommand(String commandName, int xid, FlightArguments flightArgs, int customerId) {
        this.commandName = commandName;
        this.xid = xid;
        this.flightArgs = flightArgs;
        this.customerId = customerId;
    }

    public TCPCommand(String commandName, int xid, CarArguments carArgs) {
        this.commandName = commandName;
        this.xid = xid;
        this.carArgs = carArgs;
    }

    public TCPCommand(String commandName, int xid, CarArguments carArgs, int customerId) {
        this.commandName = commandName;
        this.xid = xid;
        this.carArgs = carArgs;
        this.customerId = customerId;
    }

    public TCPCommand(String commandName, int xid, RoomArguments roomArgs) {
        this.commandName = commandName;
        this.xid = xid;
        this.roomArgs = roomArgs;
    }
    
    public TCPCommand(String commandName, int xid, RoomArguments roomArgs, int customerId) {
        this.commandName = commandName;
        this.xid = xid;
        this.roomArgs = roomArgs;
        this.customerId = customerId;
    }

    public TCPCommand(String commandName, int xid, int customerId) {
        this.commandName = commandName;
        this.xid = xid;
        this.customerId = customerId;
    }

    public TCPCommand(String commandName, int xid) {
        this.commandName = commandName;
        this.xid = xid;
    }

    public String getCommandName() {
        return commandName;
    }

    public int getXid() {
        return xid;
    }

    public FlightArguments getFlightArgs() {
        return flightArgs;
    }

    public CarArguments getCarArgs() {
        return carArgs;
    }

    public RoomArguments getRoomArgs() {
        return roomArgs;
    }
    
    public int getCustomerId() {
        return customerId;
    }

    public void setUndoData(UndoData undoData) {
        this.undoData = undoData;
    }

    public UndoData getUndoData() {
        return undoData;
    }
}
