package ftminecraft.net;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LocalConnection implements Connection {
    
    private final Queue<Message> incoming;
    private final Queue<Message> outgoing;
    private AtomicBoolean open;

    private LocalConnection(Queue<Message> incoming, Queue<Message> outgoing, AtomicBoolean open) {
        this.incoming = incoming;
        this.outgoing = outgoing;
        this.open = open;
    }

    /** Liaisons des deux bouts de la connexion */
    public static LocalConnection[] pair() {
        Queue<Message> toServer = new ConcurrentLinkedQueue<>();
        Queue<Message> toClient = new ConcurrentLinkedQueue<>();
        AtomicBoolean open = new AtomicBoolean(true);
        return new LocalConnection[]{
            new LocalConnection(toClient, toServer, open), // côté client
            new LocalConnection(toServer, toClient, open), // côté serveur
        };
    }

    @Override
    public void send(Message message) {
        if (open.get()) {
            outgoing.add(message);
        }
    }

    @Override
    public Message poll() {
        return incoming.poll();
    }

    @Override
    public boolean isOpen() {
        return open.get();
    }

    @Override 
    public void close() {
        open.set(false);
    }
}
