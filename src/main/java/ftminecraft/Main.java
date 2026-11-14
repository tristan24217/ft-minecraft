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
        for (String arg : args) {
            if (arg.equals("--screenshot")) {
                screenshotAtEnd = true;
            } else if (arg.startsWith("--frames=")) {
                try {
                    maxFrames = Long.parseLong(arg.substring("--frames=".length()));
                } catch (NumberFormatException e) {
                    System.err.println("[ft_minecraft] Option invalide ignorée : " + arg);
                }
            }
        }

        int exitCode = 0;
        Game game = new Game(maxFrames, screenshotAtEnd);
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
