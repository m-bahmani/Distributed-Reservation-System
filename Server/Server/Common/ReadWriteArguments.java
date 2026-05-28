package Server.Common;

import java.io.Serializable;

import Server.Common.*;

public class ReadWriteArguments implements Serializable {
    String key;
    RMItem item = null;

    public ReadWriteArguments(String key) {
        this.key = key;
    }

    public ReadWriteArguments(String key, RMItem item) {
        this.key = key;
        this.item = item;
    }

    public String getKey() {
        return key;
    }

    public RMItem getItem() {
        return item;
    }
}
