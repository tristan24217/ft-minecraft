package ftminecraft.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Serveur seul, sans fenêtre ni joueur local.
 */
public class DedicatedServer {

    private DedicatedServer() {}

    public static void run(long seed, int port, double startTime) throws IOException {
        Server server = new Server(seed, Path.of("saves", "seed_" + seed), startTime);
        server.start();
        server.listen(port);
        // Sauvegarde même en cas de fermeture du terminal.
        Thread hook = new Thread(server::stop, "Arrêt du serveur");
        Runtime.getRuntime().addShutdownHook(hook);
        System.out.println("[serveur] Commandes : 'say message' pour parler aux joueurs, 'stop' pour arrêter.");

        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = console.readLine()) != null) {
            String command = line.trim();
            if (command.equals("stop")) {
                break;
            } else if (command.startsWith("say ") && !command.substring(4).isBlank()) {
                server.say(command.substring(4).trim());
            } else if (!command.isEmpty()) {
                System.out.println("[serveur] Commande inconnue : " + command + " (say message, stop)");
            }
        }
        if (line == null) {
            try {
                Thread.currentThread().join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        server.stop();
        Runtime.getRuntime().removeShutdownHook(hook);
    }
    
}
