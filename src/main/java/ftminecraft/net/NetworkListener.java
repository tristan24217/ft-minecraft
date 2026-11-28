package ftminecraft.net;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.function.Consumer;

public final class NetworkListener {
    
    private final ServerSocket serverSocket;
    private final Thread thread;

    public NetworkListener(int port, Consumer<Connection> onConnection) throws IOException {
        serverSocket = new ServerSocket(port);
        thread = new Thread(() -> {
            while (!serverSocket.isClosed()) {
                try {
                    Socket socket = serverSocket.accept();
                    TcpConnection connection = new TcpConnection(socket);
                    System.out.println("[réseau] Connexion de " + connection.peer());
                    onConnection.accept(connection);
                } catch (IOException e) {
                    if (!serverSocket.isClosed()) {
                        System.err.println("[réseau] Connexion refusée : " + e.getMessage());
                    }
                }
            }
        }, "Réseau, attente des clients");
        thread.setDaemon(true);
        thread.start();
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    public void close() {
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // déjà fermé
        }
    }
}
