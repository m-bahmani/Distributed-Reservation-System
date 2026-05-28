package Shared;
import java.io.Serializable;
import Shared.Arguments.*;

public class TCPObjectReturn implements Serializable {
    private int xid;
    private Object o;

    public TCPObjectReturn(int xid, Object o) {
        this.xid = xid;
        this.o = o;
    }

    public int getXid() {
        return xid;
    }

    public Object getObject() {
        return o;
    }
}
