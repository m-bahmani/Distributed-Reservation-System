package Client;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.UnknownHostException;
import java.rmi.RemoteException;

import Shared.Arguments.*;
import Shared.*;

public class TCPClient extends Client {
    private String m_serverName = "localhost";
	private int m_serverPort = 4014;
    
    private Socket socket;
    private ObjectOutputStream objectOutputStream;
    private ObjectInputStream objectInputStream;

    public TCPClient(String serverName, int serverPort) {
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

    
    public <T> T sendCommand(TCPCommand<T> tcpCommand) throws TransactionAbortedException, InvalidTransactionException, ItemDoesNotExistException {
        
        Object o = null;
        try {
            // Send command to server.
            try {
                objectOutputStream.writeObject(tcpCommand);
            } catch (IOException e) {
                System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mSocket connection closed.");
                // e.printStackTrace();
                System.exit(1);
            }

            // Read the output from the server.
            try {
                o = objectInputStream.readObject();
            } catch (IOException | ClassNotFoundException e) {
                System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mSocket connection closed.");
                // e.printStackTrace();
                System.exit(1);
            }
        } catch (Exception e) {
            System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mUncaught exception");
			e.printStackTrace();
			System.exit(1);
        }

        if(o instanceof InvalidTransactionException)
            throw (InvalidTransactionException) o;
        else if(o instanceof TransactionAbortedException)
            throw (TransactionAbortedException) o;
        else if(o instanceof ItemDoesNotExistException)
            throw (ItemDoesNotExistException) o;
        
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
}
