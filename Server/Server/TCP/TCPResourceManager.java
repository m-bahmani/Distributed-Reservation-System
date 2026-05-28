package Server.TCP;

import Shared.*;
import Shared.Arguments.*;
import Server.Common.*;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;

public class TCPResourceManager {
    private String serverName;
    private int port;
    ArrayList<Thread> threadList;
    public static volatile boolean finished = false;

    public TCPResourceManager(String name, int port) {
		this.serverName = name;
        this.port = port;
	}

    public static void main(String[] args) {
        String name = "";
        int port = -1;

        if (args.length > 0)
		{
			name = args[0];
		}
        if (args.length > 1) {
            port = Integer.parseInt(args[1]);
        }
        if (args.length > 2)
		{
			System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mUsage: java server.TCPResourceManager" + 
            "[server_name] port");
			System.exit(1);
		}

        TCPResourceManager server = new TCPResourceManager(name, port);
        try {
            server.start();
        }
        catch (IOException e){
            System.err.println((char)27 + "[31;1mServer exception: " + (char)27 + "[0mI/O Error.");
            e.printStackTrace();
        }
    }

    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);

        System.out.println("Server '" + this.serverName + "' ready...");

        TCPResourceManagerThread rmt = null;
        boolean first = true;
        this.threadList = new ArrayList<Thread>();

        while (true)
        {
            Socket socket = null;
            try {
                socket = serverSocket.accept();
            } catch(SocketException e) {
                System.out.println("Exiting " + this.serverName + " Resource Manager.");
                break;
            }
            if(first) {
                rmt = new TCPResourceManagerThread(serverName, socket, serverSocket);
            }
            // Wait while the socket is being saved before changing it.
            while(!TCPResourceManagerThread.socketIsSaved);
            rmt.setSocket(socket);
            TCPResourceManagerThread.socketIsSaved = false;
            Thread t = new Thread(rmt);
            threadList.add(t);
            t.start();
            if(first) {
                new Thread(new Shutdown(serverSocket)).start();
                first = false;
            }
        }
    }

    class Shutdown implements Runnable {
        private ServerSocket srvSocket;

        public Shutdown(ServerSocket srvSocket) {
            this.srvSocket = srvSocket;
        }

        @Override
        public void run() {
            try {
                while(!threadList.isEmpty()) {
                    threadList.remove(0).join();
                }
                srvSocket.close();
            } catch(IOException | InterruptedException e) {
                
            }            
        }

    }
}
