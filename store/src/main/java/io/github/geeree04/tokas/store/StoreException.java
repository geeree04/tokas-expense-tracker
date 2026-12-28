package io.github.geeree04.tokas.store;

/** Something went wrong with the stored data. Its message never contains an entry. */
public class StoreException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        /** The key does not fit the file, or the file is damaged. The file is left as it is. */
        CANNOT_UNLOCK,
        /** The file was written by a newer version of the app. */
        TOO_NEW,
        /** Reading or writing failed, for example because the disk is full. */
        FAILED
    }

    private final Reason reason;

    public StoreException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
