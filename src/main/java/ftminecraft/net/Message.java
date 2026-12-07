package ftminecraft.net;

import ftminecraft.entity.PlayerSave;

/**
 * Tout ce que le client et le serveur s'échangent.
 */
public sealed interface Message {
    
    // --- client vers serveur ---

    /** Le client envoie son pseudo en premier message. */
    record Hello(int version, String name) implements Message {}

    /** Envoi de la position et du regard du joueur (plusieurs fois par secondes). */
    record PlayerMove(double x, double y, double z, float yaw, float pitch) implements Message {}

    /** Envoi de l'état du joueur à sauvegarder (régulièrement et en quittant). */
    record PlayerSnapshot(PlayerSave.State state, byte[] inventory) implements Message {}

    /** Envoi de la pose du bloc. */
    record SetBlock(int x, int y, int z, byte block) implements Message {}

    /** Le joueur maintient la touche qui accélère le temps. */
    record TimeSpeed(boolean fast) implements Message {}

    /** Le joueur frappe ce monstre. */
    record AttackMob(int id) implements Message {}

    /** Le joueur mort réapparait. */
    record Respawn() implements Message {}

    /** Le joueur donne un coup de bras. */
    record Swing() implements Message {}

    /** Le joueur jette un exemplaire un bloc dans une direction. */
    record TossItem(byte block, int count, double x, double y, double z, float dx, float dy, float dz) implements Message {}

    /** Le joueur dit quelque chose dans le chat. */
    record ChatSend(String text) implements Message {}

    /** Le client s'en va. */
    record Bye() implements Message {}

    // --- serveur vers client ---

    /** Réponse au Hello du client : envoie de la graine, de l'heure et de sa sauvegarde si disponible */
    record Welcome(int playerId, long seed, double time, PlayerSave.State saved, byte[] inventory) implements Message {}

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

    /** Un objet est tombe au sol. */
    record ItemSpawned(int id, byte block, int count, double x, double y, double z) implements Message {}

    /** Nouvelle position de l'objet au sol. */
    record ItemMoved(int id, double x, double y, double z) implements Message {}

    /** Disparition d'un objet. */
    record ItemRemoved(int id) implements Message {}

    /** La pile a changé de taille : une pile voisine du même bloc s'y est ajoutée. */
    record ItemCount(int id, int count) implements Message {}

    /** Rammasage de l'objet. */
    record ItemCollected(int id, int playerId, byte block, int count) implements Message {}

    /** Apparition d'un monstre. */
    record MobSpawned(int id, byte type, double x, double y, double z, float yaw, float pitch) implements Message {}

    /** Nouvelle position et direction d'un monstre. */
    record MobMoved(int id, double x, double y, double z, float yaw, float pitch) implements Message {}

    /** Un monstre a disparu. */
    record MobRemoved(int id) implements Message {}

    /** Renvoie les points de vie du joueur */
    record PlayerHealth(int health, float knockX, float knockY, float knockZ) implements Message {}

    /**
     * Il arrive quelque chose à un joueur ou à un monstre.
     */
    record EntityEvent(int id, boolean mob, byte event) implements Message {
        public static final byte HURT = 0;    // il vient d'être frappé
        public static final byte SWING = 1;   // il donne un coup de bras
        public static final byte DIED = 2;    // il meurt
        public static final byte BURNING = 3; // il prend feu
        public static final byte PUNCHED = 4; // il frappe
    }

    /** Une ligne de chat : from est le pseudo de celui qui parle, ou vide pour une annonce du serveur. */
    record Chat(String from, String text) implements Message {}

    /** Le serveur refuse ou renvoie le client */
    record Disconnect(String reason) implements Message {}
}
