package io.github.geeree04.tokas.sync;

/** A sync did not finish. Nothing is lost: everything is still on this device. */
public class SyncException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        /** No internet, or Google does not answer. It is tried again later. */
        OFFLINE,
        /** The person has to sign in again. */
        SIGN_IN,
        /** The Google account has no space left. */
        FULL,
        /** Another device has a newer app, and its file cannot be understood. */
        UPDATE_NEEDED,
        FAILED
    }

    private final Reason reason;

    public SyncException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
