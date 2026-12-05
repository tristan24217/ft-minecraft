package ftminecraft.server;

import java.util.HashSet;
import java.util.Set;

import ftminecraft.entity.Inventory;
import ftminecraft.entity.Player;
import ftminecraft.entity.PlayerSave;
import ftminecraft.net.Connection;

/** Ce que le serveur sait d'un client connecté. */
public class Session {
    
    final Connection connection;
    final int id;
    String name;
    boolean welcomed;
    boolean announced;
    boolean moved;
    PlayerSave save;
    PlayerSave.State state; // dernière position connue
    final Inventory inventory = new Inventory();
    boolean fastTime;
    int health = Player.MAX_HEALTH;
    boolean dead;
    long lastHurtTick = -1000;

    // Chunks dont les modifications ont déjà été envoyées.
    final Set<Long> sentChunks = new HashSet<>();
    long chunkX = Long.MIN_VALUE;
    long chunkZ = Long.MIN_VALUE;

    Session(Connection connection, int id) {
        this.connection = connection;
        this.id = id;
    }
}
