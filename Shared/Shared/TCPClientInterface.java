package Shared;

import Shared.Arguments.*;
import Shared.*;

public interface TCPClientInterface {
    public void connect();
    public <T> Object sendCommand(TCPCommand<T> tcpCommand);
    public void stop();
}
