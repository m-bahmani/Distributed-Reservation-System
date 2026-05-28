package Server.TCP;

import Shared.*;
import Shared.Arguments.*;
import Server.Common.*;
import Server.LockManager.*;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;

public class Middleware {
    private int port;
    private String flightServerName;
    private String carServerName;
    private String roomServerName;
    private int flightPort = 0;
    private int carPort = 0;
    private int roomPort = 0;

    TCPClient flightClient;
    TCPClient carClient;
    TCPClient roomClient;

    public static volatile boolean finished = false;
    
    
    public Middleware(int port, String flightServerName, String carServerName,
                     String roomServerName, int flightPort, int carPort, int roomPort) {
        this.port = port;
        this.flightServerName = flightServerName;
        this.carServerName = carServerName;
        this.roomServerName = roomServerName;
        this.flightPort = flightPort;
        this.carPort = carPort;
        this.roomPort = roomPort;
	}

    public static void main(String[] args) {
        // Usage: ./middleware.sh middleware_port flight_name flight_port car_name car_port room_name room_port
        int middlewarePort = -1;

        String flightServerName = "";
        String carServerName = "";
        String roomServerName = "";
        int flightPort = 0;
        int carPort = 0;
        int roomPort = 0;

        if (args.length > 0) {
            middlewarePort = Integer.parseInt(args[0]);
        }
		if (args.length > 1)
		{
			flightServerName = args[1];
		}
        if (args.length > 2) {
            flightPort = Integer.parseInt(args[2]);
        }
        if (args.length > 3)
		{
			carServerName = args[3];
		}
        if (args.length > 4) {
            carPort = Integer.parseInt(args[4]);
        }
        if (args.length > 5)
		{
			roomServerName = args[5];
		}
        if (args.length > 6) {
            roomPort = Integer.parseInt(args[6]);
        }
		if (args.length > 7)
		{
			System.err.println((char)27 + "[31;1mClient exception: " + (char)27 + "[0mUsage: java server.Middleware " + 
            "[middleware_port] flight_name flight_port car_name car_port room_name room_port");
			System.exit(1);
		}

        Middleware server = new Middleware(middlewarePort, flightServerName, carServerName, roomServerName, flightPort, carPort, roomPort);
        try {
            server.start();
        }
        catch (IOException e){
            System.err.println((char)27 + "[31;1mMiddleware exception: " + (char)27 + "[0mI/O Error.");
            e.printStackTrace();
        }

        final Thread mainThread = Thread.currentThread();
        Runtime.getRuntime().addShutdownHook(new Thread() {
            public void run() {
                server.stop();
                try {
                    mainThread.join();
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            }
        });
    }

    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        flightClient = new TCPClient(flightServerName, flightPort);
        carClient = new TCPClient(carServerName, carPort);
        roomClient = new TCPClient(roomServerName, roomPort);

        flightClient.connect();
        carClient.connect();
        roomClient.connect();

        System.out.println("Middleware ready...");

        MiddlewareThread mt = null;
        boolean first = true;

        while (true)
        {
            Socket socket = null;
            try {
                socket = serverSocket.accept();
            } catch (SocketException e) {
                System.out.println("Exiting Middleware.");
                break;
            }
            if(first) {
                mt = new MiddlewareThread(socket, flightClient, carClient, roomClient, serverSocket);
                first = false;
            }
            // Wait while the socket is being saved before changing it.
            while(!MiddlewareThread.socketIsSaved);
            mt.setSocket(socket);
            MiddlewareThread.socketIsSaved = false;
            Thread t = new Thread(mt);
            t.start();
        }
    }

    public void stop() {
        flightClient.stop();
        carClient.stop();
        roomClient.stop();
    }
}
