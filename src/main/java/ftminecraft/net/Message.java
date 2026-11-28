package ftminecraft.net;

import ftminecraft.entity.PlayerSave;

/**
 * Tout ce que le client et le serveur s'échangent.
 */
public sealed interface Message {
    
    // --- client vers serveur ---

    /** Le client envoie son pseudo en premier message. */
    record Hello(String name) implements Message {}

    /** Envoi de la position et du regard du joueur (plusieurs fois par secondes). */
    record PlayerMove(double x, double y, double z, float yaw, float pitch) implements Message {}

    /** Envoi de l'état du joueur à sauvegarder (régulièrement et en quittant). */
    record PlayerSnapshot(PlayerSave.State state, byte[] inventory) implements Message {}

    /** Envoi de la pose du bloc. */
    record SetBlock(int x, int y, int z, byte block) implements Message {}

    /** Le joueur maintient la touche qui accélère le temps. */
    record TimeSpeed(boolean fast) implements Message {}

    /** Le client s'en va. */
    record Bye() implements Message {}

    // --- serveur vers client ---

    /** Réponse au Hello du client : envoie de la graine, de l'heure et de sa sauvegarde si disponible */
    record Welcome(long seed, double time, PlayerSave.State saved, byte[] inventory) implements Message {}

    /** Envoie de tous les blocs modifiés pour un chunk */
    record ChunkEdits(int cx, int cz, int[] indices, byte[] blocks) implements Message {}

    /** Un autre joueur a changé un bloc. */
    record BlockChanged(int x, int y, int z, byte block) implements Message {}

    /** L'heure du serveur, et son facteur d'accélération temporel. */
    record TimeSync(double time, double speed) implements Message {}

    /** Un autre joueur est arrivé. */
    record PlayerJoined(int id, String name, double x, double y, double z, float yaw, float pitch) implements Message {}

    /** Nouvelle position d'un autre joueur. */
    record PlayerUpdate(int id, double x, double y, double z, float yaw, float pitch) implements Message {}

    /** Un autre joueur est parti. */
    record PlayerLeft(int id) implements Message {}

    /** Le serveur refuse le client */
    record Disconnect(String reason) implements Message {}
}
