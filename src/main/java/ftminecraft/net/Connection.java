package ftminecraft.net;

/**
 * Liaison entre le client et le serveur
 */
public interface Connection {
    
    void send(Message message);

    /** Le prochain message reçu, ou null s'il n'y en a pas. */
    Message poll();

    /** Renvoie faux quand la liaison est fermée d'un des deux côtés */
    boolean isOpen();

    /** Ferme la liaison en envoyant d'abord ce qui attend encore. */
    void close();

    /** Coupe tout de suite, sans rien envoyer de plus. */
    default void abort() {
        close();
    }

    /** Secondes depuis le dernier message reçu. */
    default double silentSeconds() {
        return 0;
    }
}
