package ftminecraft.client;

/**
 * Impossible de rejoindre la partie.
 */
public final class ConnectionFailedException extends RuntimeException {
    
    private static final long serialVersionUID = 1L;

    public ConnectionFailedException(String message) {
        super(message);
    }
}
