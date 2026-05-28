package Server.TCP;

import Shared.*;
import Shared.Arguments.*;
import Server.Common.*;
import Server.LockManager.*;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Date;
import java.util.HashMap;
import java.util.Set;
import java.util.Stack;
import java.util.Vector;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

public class MiddlewareThread extends ResourceManager implements Runnable {
    private Socket clientSocket;
    private TCPClient flightClient;
    private TCPClient carClient;
    private TCPClient roomClient;
    private ServerSocket srvSocket;
    volatile static boolean socketIsSaved;
    private static AtomicInteger transactionIdentifier = new AtomicInteger(0);
    
    // Maps a client socket to its list of transaction IDs
    private static ConcurrentHashMap<Socket, Vector<Integer>> clientTransactionMap = new ConcurrentHashMap<Socket, Vector<Integer>>();

    // This is to ensure thread-safety since we use a single TCP connection per RM.
    static ConcurrentHashMap<Integer, Vector<Object>> messageQueue = new ConcurrentHashMap<Integer, Vector<Object>>();
    // static ConcurrentHashMap<Integer, HashMap<String, Object>> rollbackData = new ConcurrentHashMap<Integer, HashMap<String, Object>>();
    static ConcurrentHashMap<Integer, Stack<TCPCommand>> undoStack = new ConcurrentHashMap<Integer, Stack<TCPCommand>>();
    static LockManager lockManager = new LockManager();
    static final int TTL_TIMEOUT = 60;
    private static ConcurrentHashMap<Socket, Long> timeoutMap = new ConcurrentHashMap<Socket, Long>();

    public MiddlewareThread(Socket clientSocket, TCPClient flightClient, TCPClient carClient, TCPClient roomClient, ServerSocket srvSocket) {
		super("Middleware");
        this.clientSocket = clientSocket;
        this.flightClient = flightClient;
        this.carClient = carClient;
        this.roomClient = roomClient;
        this.srvSocket = srvSocket;
        MiddlewareThread.socketIsSaved = true;
	}

    public void setSocket(Socket socket) {
        this.clientSocket = socket;
    }

    @Override
    public void run() {
        try {
            Socket socket;
            // Open an output stream to the client to write objects.
            ObjectOutputStream clientWriter = new ObjectOutputStream(clientSocket.getOutputStream());
            // Open an input stream from the client to read objects.
            ObjectInputStream clientReader = new ObjectInputStream(clientSocket.getInputStream());
            socket = clientSocket;
            // Allow other threads to change socket now.
            MiddlewareThread.socketIsSaved = true;
            // By default, the client has no active transactions.
            clientTransactionMap.put(socket, new Vector<Integer>());

            while(true) {
                try {
                    Object result = null;
                    Object o = null;

                    // Read the command from the client.
                    try {
                        System.out.flush();
                        o = clientReader.readObject();
                        if(o == null) {
                            throw new IOException("Read object is null");
                        }
                        if(timeoutMap.get(socket) != null && Double.compare((System.nanoTime() - timeoutMap.get(socket))/1E9, TTL_TIMEOUT) > 0) {
                            throw new TimeoutException("Time-to-live expired.");
                        } 
                        else {
                            // Update timeout map.
                            timeoutMap.put(socket, System.nanoTime());
                             // Send command to appropriate server and get the result.
                            result = execute((TCPCommand)o, socket, false);
                        }
                        if(Middleware.finished) {
                            throw new IOException();
                        }
                    } catch (IOException | ClassNotFoundException e) {
                        Vector<Integer> xids = clientTransactionMap.get(socket);
                        if(xids.size() > 0)
                            abort(xids.get(0), socket);
                        if(!Middleware.finished)
                            System.err.println((char)27 + "[31;1mMiddleware exception: " + (char)27 + "[0mSocket connection closed.");
                        // e.printStackTrace();
                        break;
                    }
                    catch (DeadlockException e) {
                        System.err.println((char)27 + "[31;1mMiddleware exception: " + (char)27 + "[0mDeadlock found by Lock Manager.");
                        result = new TransactionAbortedException("Encountered deadlock while performing transaction.");
                        Vector<Integer> xids = clientTransactionMap.get(socket);
                        if(xids.size() > 0)
                            abort(xids.get(0), socket);
                    } 
                    catch (TimeoutException e) {
                        System.err.println((char)27 + "[31;1mMiddleware exception: " + (char)27 + "[0mTime-to-live expired.");
                        result = new TransactionAbortedException("Time-to-live expired.");
                        Vector<Integer> xids = clientTransactionMap.get(socket);
                        if(xids.size() > 0)
                            abort(xids.get(0), socket);
                    } 
                    catch (ItemDoesNotExistException e) {
                        System.err.println((char)27 + "[31;1mMiddleware exception: " + (char)27 + "[0mItem does not exist.");
                        result = e;
                    }

                    // Write result back to client.
                    try {
                        clientWriter.writeObject(result);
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
            }
          
            clientTransactionMap.remove(socket);
            timeoutMap.remove(socket);
            socket.close();
        } catch (IOException e) {}
    }

    public Object execute(TCPCommand cmd, Socket socket, boolean undo) throws DeadlockException, ItemDoesNotExistException {
        String cmdName = cmd.getCommandName();
        FlightArguments flightArgs = cmd.getFlightArgs();
        CarArguments carArgs = cmd.getCarArgs();
        RoomArguments roomArgs = cmd.getRoomArgs();

        if (cmdName.equals("Shutdown")) {
            Middleware.finished = true;
            TCPCommand<Object> tcpCommand = new TCPCommand<Object>("Shutdown", -1);
            flightClient.sendCommand(tcpCommand);
            carClient.sendCommand(tcpCommand);
            roomClient.sendCommand(tcpCommand);
            try {
                for(Socket s : clientTransactionMap.keySet()) {
                    s.close();
                }
                srvSocket.close();
            } catch(IOException e) {
                System.out.println("Error shutting down Middleware.");
            }
            return null;
        }

        if(!cmdName.equals("Start") && !messageQueue.containsKey(cmd.getXid())) {
            return new InvalidTransactionException("Transaction with ID: " + cmd.getXid() + " is not active.");
        }

        if(!cmdName.equals("Start") && !clientTransactionMap.get(socket).contains(cmd.getXid())) {
            return new InvalidTransactionException("Transaction with ID: " + cmd.getXid() + " was not started by this client.");
        }

        if(cmdName.equals("ReserveFlight")) {
            int flightNum = flightArgs.getFlightNum();
            lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_WRITE);
            lockManager.Lock(cmd.getXid(), "Flight"+flightNum, TransactionLockObject.LockType.LOCK_WRITE);
            return reserveItem(cmd.getXid(), cmd.getCustomerId(), Flight.getKey(flightNum), String.valueOf(flightNum), flightClient);
        } else if (cmdName.equals("ReserveCar")) {
            String location = carArgs.getLocation();
            lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_WRITE);
            lockManager.Lock(cmd.getXid(), "Car"+location, TransactionLockObject.LockType.LOCK_WRITE);
            return reserveItem(cmd.getXid(), cmd.getCustomerId(), Car.getKey(location), location, carClient);
        } else if (cmdName.equals("ReserveRoom")) {
            String location = roomArgs.getLocation();
            lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_WRITE);
            lockManager.Lock(cmd.getXid(), "Room"+location, TransactionLockObject.LockType.LOCK_WRITE);
            return reserveItem(cmd.getXid(), cmd.getCustomerId(), Room.getKey(location), location, roomClient);
        } else if(cmdName.contains("Flight")) {
            if(cmdName.contains("Query")) {
                lockManager.Lock(cmd.getXid(), "Flight"+flightArgs.getFlightNum(), TransactionLockObject.LockType.LOCK_READ);
            } else {
                lockManager.Lock(cmd.getXid(), "Flight"+flightArgs.getFlightNum(), TransactionLockObject.LockType.LOCK_WRITE);
            }

            if(!undo) {
                if(cmdName.contains("Add")) {
                    FlightArguments args = new FlightArguments(flightArgs.getFlightNum());
                    TCPCommand<Boolean> tcpCommand = new TCPCommand<Boolean>("DeleteFlight", cmd.getXid(), args);
                    undoStack.get(cmd.getXid()).push(tcpCommand);
                } else if(cmdName.contains("Delete")) {
                    FlightArguments args = new FlightArguments(flightArgs.getFlightNum());
					TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("QueryFlight", cmd.getXid(), args);
                    int seats = (Integer) execute(tcpCommand, socket, true);
                    tcpCommand = new TCPCommand<Integer>("QueryFlightPrice", cmd.getXid(), args);
                    int price = (Integer) execute(tcpCommand, socket, true);
                    args = new FlightArguments(flightArgs.getFlightNum(), seats, price);
                    TCPCommand<Boolean> tcpCommand2 = new TCPCommand<Boolean>("AddFlight", cmd.getXid(), args);
                    undoStack.get(cmd.getXid()).push(tcpCommand2);
                }
            }

            TCPObjectReturn t = (TCPObjectReturn) flightClient.sendCommand(cmd);
            messageQueue.get(t.getXid()).add(t.getObject());
            Vector<Object> currentQueue = messageQueue.get(cmd.getXid());
            while(currentQueue.isEmpty());
            Object result = currentQueue.remove(0);
            if(result instanceof ItemDoesNotExistException)
                throw (ItemDoesNotExistException) result;
            // If the modification was unsuccessful, then we remove its counter command from the undo stack.
            if(!undo && (cmdName.contains("Delete") || cmdName.contains("Add")) && !((Boolean)result))
                undoStack.get(cmd.getXid()).pop();
            return result;
        } else if (cmdName.contains("Car")) {
            if(cmdName.contains("Query")) {
                lockManager.Lock(cmd.getXid(), "Car"+carArgs.getLocation(), TransactionLockObject.LockType.LOCK_READ);
            } else {
                lockManager.Lock(cmd.getXid(), "Car"+carArgs.getLocation(), TransactionLockObject.LockType.LOCK_WRITE);
            }

            if(!undo) {
                if(cmdName.contains("Add")) {
                    CarArguments args = new CarArguments(carArgs.getLocation());
                    TCPCommand<Boolean> tcpCommand = new TCPCommand<Boolean>("DeleteCars", cmd.getXid(), args);
                    undoStack.get(cmd.getXid()).push(tcpCommand);
                } else if(cmdName.contains("Delete")) {
                    CarArguments args = new CarArguments(carArgs.getLocation());
					TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("QueryCars", cmd.getXid(), args);
                    int seats = (Integer) execute(tcpCommand, socket, true);
                    tcpCommand = new TCPCommand<Integer>("QueryCarsPrice", cmd.getXid(), args);
                    int price = (Integer) execute(tcpCommand, socket, true);
                    args = new CarArguments(carArgs.getLocation(), seats, price);
                    TCPCommand<Boolean> tcpCommand2 = new TCPCommand<Boolean>("AddCars", cmd.getXid(), args);
                    undoStack.get(cmd.getXid()).push(tcpCommand2);
                }
            }

            TCPObjectReturn t = (TCPObjectReturn) carClient.sendCommand(cmd);
            messageQueue.get(t.getXid()).add(t.getObject());
            Vector<Object> currentQueue = messageQueue.get(cmd.getXid());
            while(currentQueue.isEmpty());
            Object result = currentQueue.remove(0);
            if(result instanceof ItemDoesNotExistException)
                throw (ItemDoesNotExistException) result;
            // If the modification was unsuccessful, then we remove its counter command from the undo stack.
            if(!undo && (cmdName.contains("Delete") || cmdName.contains("Add")) && !((Boolean)result))
                undoStack.get(cmd.getXid()).pop();
            return result;
        } else if (cmdName.contains("Room")) {
            if(cmdName.contains("Query")) {
                lockManager.Lock(cmd.getXid(), "Room"+roomArgs.getLocation(), TransactionLockObject.LockType.LOCK_READ);
            } else {
                lockManager.Lock(cmd.getXid(), "Room"+roomArgs.getLocation(), TransactionLockObject.LockType.LOCK_WRITE);
            }

            if(!undo) {
                if(cmdName.contains("Add")) {
                    RoomArguments args = new RoomArguments(roomArgs.getLocation());
                    TCPCommand<Boolean> tcpCommand = new TCPCommand<Boolean>("DeleteRooms", cmd.getXid(), args);
                    undoStack.get(cmd.getXid()).push(tcpCommand);
                } else if(cmdName.contains("Delete")) {
                    RoomArguments args = new RoomArguments(roomArgs.getLocation());
					TCPCommand<Integer> tcpCommand = new TCPCommand<Integer>("QueryRooms", cmd.getXid(), args);
                    int rooms = (Integer) execute(tcpCommand, socket, true);
                    tcpCommand = new TCPCommand<Integer>("QueryRoomsPrice", cmd.getXid(), args);
                    int price = (Integer) execute(tcpCommand, socket, true);
                    args = new RoomArguments(roomArgs.getLocation(), rooms, price);
                    TCPCommand<Boolean> tcpCommand2 = new TCPCommand<Boolean>("AddRooms", cmd.getXid(), args);
                    undoStack.get(cmd.getXid()).push(tcpCommand2);
                }
            }

            TCPObjectReturn t = (TCPObjectReturn) roomClient.sendCommand(cmd);
            messageQueue.get(t.getXid()).add(t.getObject());
            Vector<Object> currentQueue = messageQueue.get(cmd.getXid());
            while(currentQueue.isEmpty());
            Object result = currentQueue.remove(0);
            if(result instanceof ItemDoesNotExistException)
                throw (ItemDoesNotExistException) result;
            // If the modification was unsuccessful, then we remove its counter command from the undo stack.
            if(!undo && (cmdName.contains("Delete") || cmdName.contains("Add")) && !((Boolean)result))
                undoStack.get(cmd.getXid()).pop();
            return result;
        } else if (cmdName.contains("Customer")) {
            // Handle customer commands in Middleware.
            switch(cmdName) {
                case "AddCustomer": {
                    int cid = 0;
                    if (cmd.getCustomerId() == -1)
                        cid = this.newCustomer(cmd.getXid());
                    lockManager.Lock(cmd.getXid(), "Customer"+cid, TransactionLockObject.LockType.LOCK_WRITE);
                    if(!undo) {
                        TCPCommand<Boolean> tcpCommand = new TCPCommand<Boolean>("DeleteCustomer", cmd.getXid(), cid);
                        undoStack.get(cmd.getXid()).push(tcpCommand);
                    }
                    return cid;
                }
                case "AddCustomerID": {
                    lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_WRITE);
                    boolean result = this.newCustomer(cmd.getXid(), cmd.getCustomerId());
                    if(!undo && result) {
                        TCPCommand<Boolean> tcpCommand = new TCPCommand<Boolean>("DeleteCustomer", cmd.getXid(), cmd.getCustomerId());
                        undoStack.get(cmd.getXid()).push(tcpCommand);
                    }
                    return result;
                }
                case "DeleteCustomer": {
                    lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_WRITE);
                    boolean result = this.deleteCustomer(cmd.getXid(), cmd.getCustomerId());
                    if(result && undo)
                        undoStack.get(cmd.getXid()).pop();
                    return result;
                }
                case "QueryCustomer": {
                    lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_READ);
                    String result = this.queryCustomerInfo(cmd.getXid(), cmd.getCustomerId());
                    if(result.equals("")) {
                        throw new ItemDoesNotExistException("Customer with " + cmd.getCustomerId() + " does not exist.");
                    }
                    return result;
                }
                case "AddBackCustomer": {
                    return addBackCustomer(cmd.getXid(), cmd.getCustomerId(), (Customer) cmd.getUndoData().customer);
                }
            }
        } else if (cmdName.equals("Bundle")) {
            lockManager.Lock(cmd.getXid(), "Customer"+cmd.getCustomerId(), TransactionLockObject.LockType.LOCK_WRITE);
            System.out.println("Bundle Start");

            boolean result = true;
            for (int flightNum : flightArgs.getflightNumList()) {
                lockManager.Lock(cmd.getXid(), "Flight"+flightNum, TransactionLockObject.LockType.LOCK_WRITE);
                System.out.println("Start ReserveItem");
                result = reserveItem(cmd.getXid(), cmd.getCustomerId(), Flight.getKey(flightNum), String.valueOf(flightNum), flightClient) && result;                
                System.out.println("End ReserveItem");
            }
            if (carArgs != null) {
                String location = carArgs.getLocation();
                lockManager.Lock(cmd.getXid(), "Car"+location, TransactionLockObject.LockType.LOCK_WRITE);
                result = reserveItem(cmd.getXid(), cmd.getCustomerId(), Car.getKey(location), location, carClient) && result;
            }
            if (roomArgs != null) {
                String location = roomArgs.getLocation();
                lockManager.Lock(cmd.getXid(), "Room"+location, TransactionLockObject.LockType.LOCK_WRITE);
                result = reserveItem(cmd.getXid(), cmd.getCustomerId(), Room.getKey(location), location, roomClient) && result;
            }
            System.out.println("End Bundle");
            return result;
        } else if (cmdName.equals("Start")) {
            int _xid = transactionIdentifier.incrementAndGet();
            // Initialize the queue to store messages from the RMs (TCP connection).
            messageQueue.put(_xid, new Vector<Object>());
            // Add to the list of active transactions for this client.
            clientTransactionMap.get(socket).add(_xid);
            undoStack.put(_xid, new Stack<TCPCommand>());
            timeoutMap.put(socket, System.nanoTime());
            return _xid;
        } else if (cmdName.equals("Commit")) {
            messageQueue.remove(cmd.getXid());
            clientTransactionMap.get(socket).remove(new Integer(cmd.getXid()));
            undoStack.remove(cmd.getXid());
            lockManager.UnlockAll(cmd.getXid());
            timeoutMap.remove(socket);
            return true;
        } else if (cmdName.equals("Abort")) {
            abort(cmd.getXid(), socket);
            return true;
        } else if (cmdName.equals("UnreserveItem")) {
            UndoData undoData = cmd.getUndoData();
            return unreserveItem(cmd.getXid(), cmd.getCustomerId(), undoData.key, undoData.location, (TCPClient) undoData.client, undoData.oldPrice);
        }
        return null;
    }

    private void abort(int xid, Socket socket) throws DeadlockException, ItemDoesNotExistException {
        undoOperations(xid, socket);
        messageQueue.remove(xid);
        clientTransactionMap.get(socket).remove(new Integer(xid));
        undoStack.remove(xid);
        lockManager.UnlockAll(xid);
        timeoutMap.remove(socket);
    }

    private void undoOperations(int xid, Socket socket) throws DeadlockException, ItemDoesNotExistException {
        while(!undoStack.get(xid).isEmpty()) {
            System.out.println("Undo stack size: " + undoStack.get(xid).size());
            TCPCommand tcpCommand = undoStack.get(xid).pop();
            System.out.println(tcpCommand.getCommandName());
            execute(tcpCommand, socket, true);
        }
    }

	protected boolean reserveItem(int xid, int customerID, String key, String location, TCPClient client)
	{
		Trace.info("RM::reserveItem(" + xid + ", customer=" + customerID + ", " + key + ", " + location + ") called" );       

		// Read customer object if it exists (and read lock it)
		Customer customer = (Customer)readData(xid, Customer.getKey(customerID));
		if (customer == null)
		{
			Trace.warn("RM::reserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ")  failed--customer doesn't exist");
			return false;
		} 

		// Check if the item is available

        ReadWriteArguments rwArgs = new ReadWriteArguments(key);
        TCPCommand<RMItem> tcpCommand = new TCPCommandInternal<RMItem>("ReadData", xid, rwArgs);
        TCPObjectReturn t = (TCPObjectReturn) client.sendCommand(tcpCommand);
        messageQueue.get(t.getXid()).add(t.getObject());
        Vector<Object> currentQueue = messageQueue.get(xid);
        while(currentQueue.isEmpty());
        ReservableItem item = (ReservableItem) ((RMItem) currentQueue.remove(0));

		if (item == null)
		{
			Trace.warn("RM::reserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ") failed--item doesn't exist");
			return false;
		}
		else if (item.getCount() == 0)
		{
			Trace.warn("RM::reserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ") failed--No more items");
			return false;
		}
		else
		{            
            int oldPrice = 0;
            ReservedItem reservedItem = customer.getReservedItem(key);
            if (reservedItem != null)
                oldPrice = reservedItem.getPrice();
			customer.reserve(key, location, item.getPrice());        
			writeData(xid, customer.getKey(), customer);

			// Decrease the number of available items in the storage
			item.setCount(item.getCount() - 1);
			item.setReserved(item.getReserved() + 1);

            ReadWriteArguments rwArgs2 = new ReadWriteArguments(key, item);
            TCPCommand<Boolean> tcpCommand2 = new TCPCommandInternal<Boolean>("WriteData", xid, rwArgs2);
            client.sendCommand(tcpCommand2);

			Trace.info("RM::reserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ") succeeded");

            TCPCommand<Integer> tcpCommand3 = new TCPCommand<Integer>("UnreserveItem", xid, customerID);
            tcpCommand3.setUndoData(new UndoData(key, location, client, oldPrice));
            undoStack.get(xid).push(tcpCommand3);
			return true;
		}        
	}

    protected boolean unreserveItem(int xid, int customerID, String key, String location, TCPClient client, int oldPrice)
	{
		Trace.info("RM::unReserveItem(" + xid + ", customer=" + customerID + ", " + key + ", " + location + ") called" );       

		// Read customer object if it exists (and read lock it)
		Customer customer = (Customer)readData(xid, Customer.getKey(customerID));
		if (customer == null)
		{
			Trace.warn("RM::unReserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ")  failed--customer doesn't exist");
			return false;
		} 

		// Check if the item is available

        ReadWriteArguments rwArgs = new ReadWriteArguments(key);
        TCPCommand<RMItem> tcpCommand = new TCPCommandInternal<RMItem>("ReadData", xid, rwArgs);
        TCPObjectReturn t = (TCPObjectReturn) client.sendCommand(tcpCommand);
        messageQueue.get(t.getXid()).add(t.getObject());
        Vector<Object> currentQueue = messageQueue.get(xid);
        while(currentQueue.isEmpty());
        ReservableItem item = (ReservableItem) ((RMItem) currentQueue.remove(0));

		if (item == null)
		{
			Trace.warn("RM::unReserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ") failed--item doesn't exist");
			return false;
		}
		else
		{
			customer.unreserve(key, location, oldPrice);        
			writeData(xid, customer.getKey(), customer);

			// Increase the number of available items in the storage
			item.setCount(item.getCount() + 1);
			item.setReserved(item.getReserved() - 1);

            ReadWriteArguments rwArgs2 = new ReadWriteArguments(key, item);
            TCPCommand<Boolean> tcpCommand2 = new TCPCommandInternal<Boolean>("WriteData", xid, rwArgs2);
            client.sendCommand(tcpCommand2);

			Trace.info("RM::unReserveItem(" + xid + ", " + customerID + ", " + key + ", " + location + ") succeeded");
			return true;
		}        
	}

    @Override
    public boolean deleteCustomer(int xid, int customerID)  throws DeadlockException
	{
		Trace.info("RM::deleteCustomer(" + xid + ", " + customerID + ") called");
		Customer customer = (Customer)readData(xid, Customer.getKey(customerID));
        UndoData undoData;
		if (customer == null)
		{
			Trace.warn("RM::deleteCustomer(" + xid + ", " + customerID + ") failed--customer doesn't exist");
			return false;
		}
		else
		{           
            undoData = new UndoData(customer.clone());
			// Increase the reserved numbers of all reservable items which the customer reserved. 
 			RMHashMap reservations = customer.getReservations();
            TCPClient client = null;
			for (String reservedKey : reservations.keySet())
			{   
                if(reservedKey.contains("flight")) {
                    client = flightClient;
                    int flightNum = Integer.parseInt(reservedKey.split("-")[1]);
                    lockManager.Lock(xid, "Flight"+flightNum, TransactionLockObject.LockType.LOCK_WRITE);
                }
                else if(reservedKey.contains("car")) {
                    client = carClient;
                    String location = reservedKey.split("-")[1];
                    lockManager.Lock(xid, "Car"+location, TransactionLockObject.LockType.LOCK_WRITE);
                }
                else if(reservedKey.contains("room")) {
                    client = roomClient;
                    String location = reservedKey.split("-")[1];
                    lockManager.Lock(xid, "Room"+location, TransactionLockObject.LockType.LOCK_WRITE);
                }
                else {
                    Trace.info("RM::deleteCustomer(" + xid + ", " + customerID + "): Invalid reserved item type encountered.");
                    continue;
                }
				ReservedItem reserveditem = customer.getReservedItem(reservedKey);
				Trace.info("RM::deleteCustomer(" + xid + ", " + customerID + ") has reserved " + reserveditem.getKey() + " " +  reserveditem.getCount() +  " times");

                ReadWriteArguments rwArgs = new ReadWriteArguments(reserveditem.getKey());
                TCPCommand<RMItem> tcpCommand = new TCPCommandInternal<RMItem>("ReadData", xid, rwArgs);
                TCPObjectReturn t = (TCPObjectReturn) client.sendCommand(tcpCommand);
                messageQueue.get(t.getXid()).add(t.getObject());
                Vector<Object> currentQueue = messageQueue.get(xid);
                while(currentQueue.isEmpty());
                ReservableItem item = (ReservableItem) ((RMItem) currentQueue.remove(0));

				Trace.info("RM::deleteCustomer(" + xid + ", " + customerID + ") has reserved " + reserveditem.getKey() + " which is reserved " +  item.getReserved() +  " times and is still available " + item.getCount() + " times");
                item.setReserved(item.getReserved() - reserveditem.getCount());
				item.setCount(item.getCount() + reserveditem.getCount());

                ReadWriteArguments rwArgs2 = new ReadWriteArguments(item.getKey(), item);
                TCPCommand<Boolean> tcpCommand2 = new TCPCommandInternal<Boolean>("WriteData", xid, rwArgs2);
                client.sendCommand(tcpCommand2);
			}

			// Remove the customer from the storage
			removeData(xid, customer.getKey());
			Trace.info("RM::deleteCustomer(" + xid + ", " + customerID + ") succeeded");

            TCPCommand<Boolean> tcpCommand3 = new TCPCommand<Boolean>("AddBackCustomer", xid, customerID);
            tcpCommand3.setUndoData(undoData);
            undoStack.get(xid).push(tcpCommand3);

			return true;
		}
	}

    public boolean addBackCustomer(int xid, int customerID, Customer customerCloned)  throws DeadlockException {
        Trace.info("RM::addBackCustomer(" + xid + ", " + customerID + ") called");

        writeData(xid, customerCloned.getKey(), customerCloned);
		// Customer customer = (Customer)readData(xid, Customer.getKey(customerID));

        TCPClient client = null;
        for (String reservedKey : customerCloned.getReservations().keySet())
        {   
            if(reservedKey.contains("flight")) {
                client = flightClient;
                int flightNum = Integer.parseInt(reservedKey.split("-")[1]);
                lockManager.Lock(xid, "Flight"+flightNum, TransactionLockObject.LockType.LOCK_WRITE);
            }
            else if(reservedKey.contains("car")) {
                client = carClient;
                String location = reservedKey.split("-")[1];
                lockManager.Lock(xid, "Car"+location, TransactionLockObject.LockType.LOCK_WRITE);
            }
            else if(reservedKey.contains("room")) {
                client = roomClient;
                String location = reservedKey.split("-")[1];
                lockManager.Lock(xid, "Room"+location, TransactionLockObject.LockType.LOCK_WRITE);
            }
            else {
                Trace.info("RM::addBackCustomer(" + xid + ", " + customerID + "): Invalid reserved item type encountered.");
                continue;
            }
            ReservedItem reserveditem = customerCloned.getReservedItem(reservedKey);
            Trace.info("RM::addBackCustomer(" + xid + ", " + customerID + ") has reserved " + reserveditem.getKey() + " " +  reserveditem.getCount() +  " times");

            ReadWriteArguments rwArgs = new ReadWriteArguments(reserveditem.getKey());
            TCPCommand<RMItem> tcpCommand = new TCPCommandInternal<RMItem>("ReadData", xid, rwArgs);
            TCPObjectReturn t = (TCPObjectReturn) client.sendCommand(tcpCommand);
            messageQueue.get(t.getXid()).add(t.getObject());
            Vector<Object> currentQueue = messageQueue.get(xid);
            while(currentQueue.isEmpty());
            ReservableItem item = (ReservableItem) ((RMItem) currentQueue.remove(0));

            Trace.info("RM::addBackCustomer(" + xid + ", " + customerID + ") has reserved " + reserveditem.getKey() + " which is reserved " +  item.getReserved() +  " times and is still available " + item.getCount() + " times");
            item.setReserved(item.getReserved() + reserveditem.getCount());
            item.setCount(item.getCount() - reserveditem.getCount());

            ReadWriteArguments rwArgs2 = new ReadWriteArguments(item.getKey(), item);
            TCPCommand<Boolean> tcpCommand2 = new TCPCommandInternal<Boolean>("WriteData", xid, rwArgs2);
            client.sendCommand(tcpCommand2);
        }
		
        Trace.info("RM::addBackCustomer(" + xid + ", " + customerID + ") succeeded");
        return true;
    }
}
