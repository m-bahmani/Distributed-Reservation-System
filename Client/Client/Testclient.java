package Client;

import java.util.*;
import java.io.*;
import java.rmi.RemoteException;
import java.rmi.ConnectException;
import java.rmi.ServerException;
import java.rmi.UnmarshalException;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.UnknownHostException;

import Shared.Arguments.*;
import Shared.*;

public class Testclient extends Client implements TCPClientInterface {
    private String m_serverName = "localhost";
	private int m_serverPort = 4014;
    
    private Socket socket;
    private ObjectOutputStream objectOutputStream;
    private ObjectInputStream objectInputStream;

    public Testclient(String serverName, int serverPort) {
        this.m_serverName = serverName;
        this.m_serverPort = serverPort;
    }

    public static void main(String[] args) {
        String serverName = "";
        int serverPort = -1;
        if (args.length > 0)
		{
			serverName = args[0];
		}
		if (args.length > 1)
		{
			serverPort = Integer.parseInt(args[1]);
		}
		if (args.length > 2)
		{
			System.err.println((char)27 + "[31;1mClient exception: " + (char)27 + "[0mUsage: java client.TCPClient [server_hostname [server_port]]");
			System.exit(1);
		}

        try {
            TCPClient client = new TCPClient(serverName, serverPort);
            client.connect();
            client.start();
            client.stop();
        } catch(Exception e) {
			System.err.println((char)27 + "[31;1mClient exception: " + (char)27 + "[0mUncaught exception");
			e.printStackTrace();
			System.exit(1);
        }
    }

    public void connect() {
        try {
			boolean first = true;
			while (true) {
				try {
                    // Establish a socket with the server using the given port.
					socket = new Socket(m_serverName, m_serverPort);
                    // Open an output stream to the server to write objects.
                    objectOutputStream = new ObjectOutputStream(socket.getOutputStream());
                    // Open an input stream from the server to read objects.
                    objectInputStream = new ObjectInputStream(socket.getInputStream());
                    System.out.println("Connected to '" + m_serverName + "' server [Port:" + m_serverPort + "]");
					break;
				}
				catch (IOException e) {
					if (first) {
						System.out.println("Waiting for '" + m_serverName + "' server [Port: " + m_serverPort + "]");
						first = false;
					}
				}
				Thread.sleep(500);
			}
		}
		catch (Exception e) {
			System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mUncaught exception");
			e.printStackTrace();
			System.exit(1);
		}
    }

    @SuppressWarnings("unchecked")
    public <T> T sendCommand(TCPCommand<T> tcpCommand) {
        Object o = null;
        try {
            // Send command to server.
            try {
                objectOutputStream.writeObject(tcpCommand);
            } catch (IOException e) {
                System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mError reading object from server.");
                e.printStackTrace();
                System.exit(1);
            }

            // Read the output from the server.
            try {
                o = objectInputStream.readObject();
            } catch (IOException | ClassNotFoundException e) {
                System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mError reading object from server.");
                e.printStackTrace();
                System.exit(1);
            }
        } catch (Exception e) {
            System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mUncaught exception");
			e.printStackTrace();
			System.exit(1);
        }
        return (T) o;
    }

    public void stop() {
        try {
            objectOutputStream.close();
            objectInputStream.close();
            socket.close();
        } catch (Exception e) {
            System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mClient shutdown had errors.");
            e.printStackTrace();
			System.exit(1);
        }
    }
	@Override
	public void start()
	{
		// Prepare for reading commands
		
		System.out.println("Looping;");
      	Random rand = new Random(); //instance of random class

		addCarTransaction("aaa", 1000,rand.nextInt(1000));
		addCarTransaction("bbb", 1000,rand.nextInt(1000));
		addCarTransaction("ccc", 1000,rand.nextInt(1000));
		addBundle(1000, 1000, 100, "bbb", 1000, 1000, 50);
		for(int i=0;i<100;i++)
		{
			// involving just one RM
			reserveCarTransaction("aaa", "bbb", "ccc");
			// involving all three
			reserveBundle(100,"bbb");
		}
	}
	private void addCarTransaction(String location, int numCars, int price){
		// start , returns xid
		System.out.println("Starting new transaction...");
		TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("Start", 0);
		int _xid = sendCommand(tcpCommand);
		System.out.println("Transaction started. The transaction Id is: " + _xid);

		executeCommandString("Addcars,"+_xid+","+location+","+numCars+","+price+"\n");
		executeCommandString("QueryCars,"+_xid+","+location+"\n");
		executeCommandString("Commit,");
		
	}
	private void addBundle(int numCars, int price, int flightNum, String location, int numRooms, int numSeats, int seatPrice){
		// start , returns xid
		System.out.println("Starting new transaction...");
		TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("Start", 0);
		int _xid = sendCommand(tcpCommand);
		System.out.println("Transaction started. The transaction Id is: " + _xid);

		executeCommandString("Addcars,"+_xid+","+location+","+numCars+","+price+"\n");
		executeCommandString("AddRooms,"+_xid+","+location+","+numRooms+","+price+"\n");
		executeCommandString("AddFlight,"+_xid+","+flightNum+","+numSeats+","+seatPrice+"\n");
		executeCommandString("Commit,");
		
	}
	public void reserveBundle(int flightNum, String location){
		System.out.println("Starting new transaction...");
		TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("Start", 0);
		int _xid = sendCommand(tcpCommand);
		System.out.println("Transaction started. The transaction Id is: " + _xid);
		TCPCommand<Integer> tcpCommand2 = new TCPCommand<Integer>("AddCustomer", _xid);
		int customerID = sendCommand(tcpCommand2);
		executeCommandString("ReserveCar,"+_xid+","+customerID+","+location+"\n");
		executeCommandString("ReserveRoom,"+_xid+","+customerID+","+location+"\n");
		executeCommandString("ReserveFlight,"+_xid+","+customerID+","+flightNum+"\n");
		executeCommandString("Commit,");
	}
	private void reserveCarTransaction(String location1, String location2, String location3){
		// start , returns xid
		System.out.println("Starting new transaction...");
		TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("Start", 0);
		int _xid = sendCommand(tcpCommand);
		System.out.println("Transaction started. The transaction Id is: " + _xid);
		TCPCommand<Integer> tcpCommand2 = new TCPCommand<Integer>("AddCustomer", _xid);
		int customerID = sendCommand(tcpCommand2);
		executeCommandString("ReserveCar,"+_xid+","+customerID+","+location1+"\n");
		executeCommandString("ReserveCar,"+_xid+","+customerID+","+location2+"\n");
		executeCommandString("ReserveCar,"+_xid+","+customerID+","+location3+"\n");
		executeCommandString("Commit,");
	}
	
	private void executeCommandString(String command){
		Vector<String> arguments = new Vector<String>();
		try {
				arguments = parse(command);
				Command cmd = Command.fromString((String)arguments.elementAt(0));
				try {
					execute(cmd, arguments);
				}
				catch (ConnectException e) {
					connect();
					execute(cmd, arguments);
				}
			}
			catch (IllegalArgumentException|ServerException e) {
				System.err.println((char)27 + "[31;1mCommand exception: " + (char)27 + "[0m" + e.getLocalizedMessage());
			}
			catch (ConnectException|UnmarshalException e) {
				System.err.println((char)27 + "[31;1mCommand exception: " + (char)27 + "[0mConnection to server lost");
			}
			catch (Exception e) {
				System.err.println((char)27 + "[31;1mCommand exception: " + (char)27 + "[0mUncaught exception");
				e.printStackTrace();
			}
	}
}
