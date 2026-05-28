package Shared;

import java.io.Serializable;

public class ItemDoesNotExistException extends Exception implements Serializable {
    public ItemDoesNotExistException(String message) {
        super(message);
    }
}
