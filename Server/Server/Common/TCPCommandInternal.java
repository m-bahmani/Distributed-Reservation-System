package Server.Common;

import Shared.Arguments.*;

public class TCPCommandInternal<T> extends TCPCommand<T> {
    private ReadWriteArguments rwArgs;
    
    public TCPCommandInternal(String commandName, int xid, ReadWriteArguments rwArgs) {
        super(commandName, xid);
        this.rwArgs = rwArgs;
    }

    public ReadWriteArguments getRwArgs() {
        return rwArgs;
    }
}
