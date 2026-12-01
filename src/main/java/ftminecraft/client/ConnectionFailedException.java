package ftminecraft.client;

/**
 * Impossible de rejoindre la partie.
 */
public final class ConnectionFailedException extends RuntimeException {
    
    private static final long serialVersionU1D = 1L;

    public ConnectionFailedException(String message) {
        super(message);
    }
}
