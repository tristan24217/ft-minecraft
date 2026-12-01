package ftminecraft.net;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Liaison par le réseau TCP.
 */
public final class TcpConnection implements Connection {
    
    public static final int DEFAULT_PORT = 25565;
    private static final int MAX_MESSAGE = 1 << 20;
    private static final int CONNECT_TIMEOUT_MS = 5000;
    // Nombre max de messages en attente d'envoi (programme bloqué, réseau saturé).
    private static final int MAX_BACKLOG = 50_000;

    private final Socket socket;
    private final String peer;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Queue<Message> incoming = new ConcurrentLinkedQueue<>();
    private final BlockingQueue<Message> outgoing = new LinkedBlockingQueue<>();
    private AtomicBoolean open = new AtomicBoolean(true);
    private volatile boolean closing;
    private volatile long lastReceived = System.nanoTime();
    private final Thread writer;

    /** Connection au serveur */
    public static TcpConnection connect(String host, int port) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        return new TcpConnection(socket);
    }

    /** Liaison sur socket déjà connectée */
    public TcpConnection(Socket socket) throws IOException {
        this.socket = socket;
        this.peer = socket.getRemoteSocketAddress().toString();
        socket.setTcpNoDelay(true);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

        Thread reader = new Thread(this::readLoop, "Réseau, lecture " + peer);
        reader.setDaemon(true);
        reader.start();
        writer = new Thread(this::writeLoop, "Réseau, écriture " + peer);
        writer.setDaemon(true);
        writer.start();
    }

    public String peer() {
        return peer;
    }

    private void readLoop() {
        try {
            while (open.get()) {
                int length = in.readInt();
                if (length <= 0 || length > MAX_MESSAGE) {
                    throw new IOException("longueur de message invalide : " + length);
                }
                byte[] data = new byte[length];
                in.readFully(data);
                incoming.add(MessageCodec.decode(data));
                lastReceived = System.nanoTime();
            }
        } catch (EOFException e) {
            // L'autre côté a fermé la liaison (fin normale).
        } catch (IOException e) {
            if (open.get() && !closing) {
                System.err.println("[réseau] Liaison avec " + peer + " coupée : " + e.getMessage());
            }
        } finally {
            shutdown();
        }
    }

    private void writeLoop() {
        try {
            while (open.get()) {
                Message message = outgoing.poll(100, TimeUnit.MILLISECONDS);
                if (message == null) {
                    if (closing) {
                        break;
                    }
                    continue;
                }
                // On écrit tout ce qui attend, puis on envoie d'un coup.
                do {
                    byte[] data = MessageCodec.encode(message);
                    out.writeInt(data.length);
                    out.write(data);
                } while ((message = outgoing.poll()) != null);
                out.flush();
            }
        } catch (IOException | InterruptedException e) {
            // Liaison coupée
        } finally {
            shutdown();
        }
    }

    @Override
    public void send(Message message) {
        if (open.get() && !closing) {
            if (outgoing.size() >= MAX_BACKLOG) {
                System.err.println("[réseau] " + peer + " ne lit plus ses messages : liaison coupée");
                shutdown();
                return;
            }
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

    /** Ferme la liaison après avoir envoyé ce qui attend encore. */
    @Override
    public void close() {
        closing = true;
        if (Thread.currentThread() != writer) {
            try {
                writer.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        shutdown();
    }

    @Override
    public void abort() {
        closing = true;
        shutdown();
    }

    @Override
    public double silentSeconds() {
        return (System.nanoTime() - lastReceived) / 1e9;
    }

    private void shutdown() {
        if (open.getAndSet(false)) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // déjà fermée
            }
        }
    }
}
