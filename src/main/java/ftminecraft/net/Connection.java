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

    void close();
}
