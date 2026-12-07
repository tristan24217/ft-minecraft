package ftminecraft;

import ftminecraft.client.ConnectionFailedException;
import ftminecraft.client.Game;
import ftminecraft.net.TcpConnection;
import ftminecraft.server.DedicatedServer;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

public final class Main {

    private Main() {}

    public static void main(String[] args) {
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));
        }

        long maxFrames = -1;
        boolean screenshotAtEnd = false;
        double startX = 0.5;
        double startZ = 0.5;
        double autoFlySpeed = 0;
        long seed = 42;
        String name = "Joueur";
        double startY = Double.NaN;
        boolean positionGiven = false;
        float startYaw = 0;
        float startPitch = -15;
        double startHour = 8.9;
        int hostPort = 0;
        String connectHost = null;
        int connectPort = TcpConnection.DEFAULT_PORT;
        int serverPort = 0;
        boolean windowed = false;

        for (String arg : args) {
            try {
                if (arg.equals("--screenshot")) {
                    screenshotAtEnd = true;
                } else if (arg.startsWith("--frames=")) {
                    maxFrames = Long.parseLong(arg.substring("--frames=".length()));
                } else if (arg.startsWith("--fly=")) {
                    autoFlySpeed = Math.max(0, Math.min(10_000, Double.parseDouble(arg.substring("--fly=".length()))));
                } else if (arg.startsWith("--pos=")) {
                    String[] parts = arg.substring("--pos=".length()).split(",");
                    double x = Double.parseDouble(parts[0]);
                    double z = Double.parseDouble(parts[parts.length - 1]);
                    if (parts.length == 3) {
                        startY = Math.max(-64, Math.min(512, Double.parseDouble(parts[1])));
                    }
                    if (Math.abs(x) > 1.0e9 || Math.abs(z) > 1.0e9) {
                        throw new IllegalArgumentException("position hors limites");
                    }
                    startX = x;
                    startZ = z;
                    positionGiven = true;
                                } else if (arg.equals("--host") || arg.startsWith("--host=")) {
                    hostPort = arg.contains("=") ? port(arg.substring("--host=".length())) : TcpConnection.DEFAULT_PORT;
                } else if (arg.equals("--server") || arg.startsWith("--server=")) {
                    serverPort = arg.contains("=") ? port(arg.substring("--server=".length())) : TcpConnection.DEFAULT_PORT;
                } else if (arg.startsWith("--connect=")) {
                    String address = arg.substring("--connect=".length());
                    int colon = address.lastIndexOf(':');
                    if (colon > 0) {
                        connectPort = port(address.substring(colon + 1));
                        address = address.substring(0, colon);
                    }
                    if (address.isEmpty()) {
                        throw new IllegalArgumentException("adresse vide");
                    }
                    connectHost = address;
                } else if (arg.equals("--windowed")) {
                    windowed = true;
                } else if (arg.startsWith("--name=")) {
                    name = arg.substring("--name=".length());
                } else if (arg.startsWith("--seed=")) {
                    seed = Long.parseLong(arg.substring("--seed=".length()));
                } else if (arg.equals("--xray")) {
                    ftminecraft.client.render.ChunkMesher.xray = true;
                } else if (arg.startsWith("--look=")) {
                    String[] parts = arg.substring("--look=".length()).split(",");
                    startYaw = Float.parseFloat(parts[0]);
                    startPitch = Float.parseFloat(parts[1]);
                } else if (arg.startsWith("--time=")) {
                    startHour = Double.parseDouble(arg.substring("--time=".length()));
                } else {
                    System.err.println("[ft_minecraft] Option inconnue ignorée : " + arg);
                }
            } catch (RuntimeException e) {
                System.err.println("[ft_minecraft] Option invalide ignorée : " + arg);
            }
        }

        if (serverPort == 0 && MacLauncher.needsRelaunch()) {
            try {
                System.exit(MacLauncher.relaunch(args));
            } catch (Exception e) {
                System.err.println("[ft_minecraft] Relance impossible (" + e.getMessage()
                        + "). Lance plutôt : java -XstartOnFirstThread -jar ft_minecraft.jar");
                System.exit(1);
            }
        }
        System.setProperty("java.awt.headless", "true");

        if (serverPort != 0) {
            try {
                DedicatedServer.run(seed, serverPort, startHour / 24);
            } catch (Throwable t) {
                System.err.println("[serveur] Erreur fatale : " + t);
                t.printStackTrace();
                System.exit(1);
            }
            System.exit(0);
        }

        int exitCode = 0;
        Game game = new Game(new Game.Options(maxFrames, screenshotAtEnd, startX, startY, startZ, autoFlySpeed, seed,
                startYaw, startPitch, positionGiven, startHour, name, hostPort, connectHost, connectPort, windowed));
        try {
            game.run();
        } catch (ConnectionFailedException e) {
            System.err.println("[ft_minecraft] " + e.getMessage());
            exitCode = 1;
        } catch (Throwable t) {
            System.err.println("[ft_minecraft] Erreur fatale : " + t);
            t.printStackTrace();
            exitCode = 1;
        } finally {
            game.shutdown();
        }
        System.exit(exitCode);
    }

    private static int port(String text) {
        int port = Integer.parseInt(text);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("port hors limites");
        }
        return port;
    }
}
