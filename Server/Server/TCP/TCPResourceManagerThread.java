package Server.TCP;

import Shared.*;
import Shared.Arguments.*;
import Server.Common.*;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

public class TCPResourceManagerThread extends ResourceManager implements Runnable {
    private Socket socket;
    private ServerSocket srvSocket;
    volatile static boolean socketIsSaved;

    public TCPResourceManagerThread(String name, Socket socket, ServerSocket srvSocket) {
        super(name);
        this.socket = socket;
        this.srvSocket = srvSocket;
        TCPResourceManagerThread.socketIsSaved = true;
    }

    public void setSocket(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try {
            Socket socketCopy;
            ObjectOutputStream writer = null;
            ObjectInputStream reader = null;
            // Open an output stream to the middleware to write objects.
            writer = new ObjectOutputStream(socket.getOutputStream());
            // Open an input stream from the middleware to read objects.
            reader = new ObjectInputStream(socket.getInputStream());
            socketCopy = socket;
            // Allow other threads to change socket now.
            TCPResourceManagerThread.socketIsSaved = true;

            while(true) {
                try {
                    Object result = null;

                    // Read the command from the middleware.
                    try {
                        System.out.flush();
                        Object o = reader.readObject();
                        if(o == null) {
                            throw new IOException("Read object is null");
                        }
                        // Execute the command and store the result.
                        result = execute((TCPCommand)o);
                    } catch (IOException | ClassNotFoundException e) {
                        System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mSocket connection closed.");
                        // e.printStackTrace();
                        break;
                    }

                    // Write result back to middleware.
                    try {
                        writer.writeObject(result);
                    } catch (IOException e) {
                        System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mError writing object to server.");
                        e.printStackTrace();
                        break;
                    }
                } catch (Exception e) {
                    System.err.println((char)27 + "[31;1mMiddleware exception: " + (char)27 + "[0mUncaught exception");
                    e.printStackTrace();
                    return;
                }
                // Check if shutdown was issued.
                if(TCPResourceManager.finished) throw new IOException();
            }
          
            socketCopy.close();
        } catch (IOException e) {}
    }

    public Object execute(TCPCommand cmd) {
        String cmdName = cmd.getCommandName();
        FlightArguments flightArgs = cmd.getFlightArgs();
        CarArguments carArgs = cmd.getCarArgs();
        RoomArguments roomArgs = cmd.getRoomArgs();
        ReadWriteArguments rwArgs;

        switch(cmdName) {
            case "Shutdown":
                TCPResourceManager.finished = true;
                break;
            case "AddFlight":
                return new TCPObjectReturn(cmd.getXid(), 
                    this.addFlight(cmd.getXid(), flightArgs.getFlightNum(), flightArgs.getFlightSeats(), flightArgs.getFlightPrice()));
            case "DeleteFlight":
                return new TCPObjectReturn(cmd.getXid(), this.deleteFlight(cmd.getXid(), flightArgs.getFlightNum()));
            case "QueryFlight":
                return queryResult(cmd.getXid(), this.queryFlight(cmd.getXid(), flightArgs.getFlightNum()), "Flight", "ID", 
                    Integer.toString(flightArgs.getFlightNum()));
            case "QueryFlightPrice":
                return queryResult(cmd.getXid(), this.queryFlightPrice(cmd.getXid(), flightArgs.getFlightNum()), "Flight", "ID",
                    Integer.toString(flightArgs.getFlightNum()));
            case "AddCars":
                return new TCPObjectReturn(cmd.getXid(), 
                    this.addCars(cmd.getXid(), carArgs.getLocation(), carArgs.getNumCars(), carArgs.getCarPrice()));
            case "DeleteCars":
                return new TCPObjectReturn(cmd.getXid(), this.deleteCars(cmd.getXid(), carArgs.getLocation()));
            case "QueryCars":
                return queryResult(cmd.getXid(), this.queryCars(cmd.getXid(), carArgs.getLocation()), "Car", "location", 
                    carArgs.getLocation());
            case "QueryCarsPrice":
                return queryResult(cmd.getXid(), this.queryCarsPrice(cmd.getXid(), carArgs.getLocation()), "Car", "location", 
                    carArgs.getLocation());
            case "AddRooms":
                return new TCPObjectReturn(cmd.getXid(), 
                    this.addRooms(cmd.getXid(), roomArgs.getLocation(), roomArgs.getNumRooms(), roomArgs.getRoomPrice()));
            case "DeleteRooms":
                return new TCPObjectReturn(cmd.getXid(), this.deleteRooms(cmd.getXid(), roomArgs.getLocation()));
            case "QueryRooms":
                return queryResult(cmd.getXid(), this.queryRooms(cmd.getXid(), roomArgs.getLocation()), "Room", "location", 
                    roomArgs.getLocation());
            case "QueryRoomsPrice":
                return queryResult(cmd.getXid(), this.queryRoomsPrice(cmd.getXid(), roomArgs.getLocation()), "Room", "location", 
                    roomArgs.getLocation());
            case "ReadData":
                rwArgs = ((TCPCommandInternal)cmd).getRwArgs();
                return new TCPObjectReturn(cmd.getXid(), this.readData(cmd.getXid(), rwArgs.getKey()));
            case "WriteData":
                rwArgs = ((TCPCommandInternal)cmd).getRwArgs();
                this.writeData(cmd.getXid(), rwArgs.getKey(), rwArgs.getItem());
                return new TCPObjectReturn(cmd.getXid(), true);
        }

        return null;
    }

    private TCPObjectReturn queryResult(int xid, int num, String dataType, String keyType, String key) {
        if(num == -1)
            return new TCPObjectReturn(xid, new ItemDoesNotExistException(dataType + " with " + keyType + " " + key + " does not exist"));
        return new TCPObjectReturn(xid, num);
    }
}
