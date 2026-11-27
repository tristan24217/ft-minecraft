package ftminecraft;

import ftminecraft.client.Game;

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

        int exitCode = 0;
        Game game = new Game(new Game.Options(maxFrames, screenshotAtEnd, startX, startY, startZ, autoFlySpeed, seed,
                startYaw, startPitch, positionGiven, startHour, name));
        try {
            game.run();
        } catch (Throwable t) {
            System.err.println("[ft_minecraft] Erreur fatale : " + t);
            t.printStackTrace();
            exitCode = 1;
        } finally {
            game.shutdown();
        }
        System.exit(exitCode);
    }
}
