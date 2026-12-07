package ftminecraft.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.LockSupport;

import ftminecraft.client.DayCycle;
import ftminecraft.entity.Inventory;
import ftminecraft.entity.Player;
import ftminecraft.entity.PlayerSave;
import ftminecraft.net.Connection;
import ftminecraft.net.LanAddresses;
import ftminecraft.net.Message;
import ftminecraft.net.MessageCodec;
import ftminecraft.net.NetworkListener;
import ftminecraft.world.Block;
import ftminecraft.world.Chunk;
import ftminecraft.world.WorldEdits;

/**
 * Le serveur : il fait autorité sur le monde partagé. Il garde et sauvegarde les blocs modifiés et
 * les joueurs, fait avancer l'heure, et prévient chaque client de ce qui change.
 */
public final class Server {
    
    public static final int TICKS_PER_SECOND = 20;
    private static final double TICK = 1.0 / TICKS_PER_SECOND;
    private static final int EDIT_RADIUS = 20; // chunks autour du joueur dont on envoie les changements
    private static final double FAST_TIME_SPEED = 60;
    private static final int TIME_SYNC_TICKS = TICKS_PER_SECOND; // heure renvoyée une fois par seconde
    private static final int AUTOSAVE_TICKS = 10 * TICKS_PER_SECOND;
    private static final int MAX_PLAYERS = 8;
    // Déconnexion du client au bout 30 s sans réponse
    private static final double TIMEOUT_SECONDS = 30;
    private static final int MAX_CHAT_LENGTH = 100;
    private static final int INVULNERABLE_TICKS = 10;
    private static final int REGEN_DELAY_TICKS = 5 * TICKS_PER_SECOND;
    private static final int REGEN_INTERVAL_TICKS = 3 * TICKS_PER_SECOND; // récupération d'un demi-coeur / 3s

    private final long seed;
    private final Path directory;
    private final WorldEdits edits;
    private final ServerWorld world;
    private final ItemManager items;
    private final MobManager mobs;
    private final Queue<Connection> incoming = new ConcurrentLinkedQueue<>();
    private final List<Session> sessions = new ArrayList<>();
    private final Queue<String> consoleMessages = new ConcurrentLinkedQueue<>();

    private double time;
    private long ticks;
    private int nextPlayerId = 1;

    private Thread thread;
    private volatile boolean running;
    private NetworkListener listener;

    public Server(long seed, Path directory, double startTime) {
        this.seed = seed;
        this.directory = directory;
        this.edits = new WorldEdits(directory);
        this.world = new ServerWorld(seed, edits);
        this.items = new ItemManager(world, message -> broadcast(message, null));
        this.mobs = new MobManager(world, message -> broadcast(message, null), this::hurtPlayer);
        this.time = startTime - Math.floor(startTime);
    }

    public void start() {
        running = true;
        thread = new Thread(this::run, "Serveur");
        thread.start();
        System.out.println("[serveur] Démarré, graine " + seed + ", sauvegarde dans " + directory.toAbsolutePath());
    }

    /** Accepte les clients par le réseau */
        public void listen(int port) throws IOException {
        listener = new NetworkListener(port, this::accept);
        System.out.println("[serveur] En attente de joueurs sur le port " + listener.port()
                + ". Les autres ordinateurs du réseau peuvent rejoindre avec --connect= suivi de l'une de ces adresses :");
        for (String address : LanAddresses.describe()) {
            System.out.println("[serveur]   " + address);
        }
    }

    /** Accueil d'un nouveau client */
    public void accept(Connection connection) {
        incoming.add(connection);
    }

    public void say(String text) {
        consoleMessages.add(text);
    }

    /** Arrête le serveur après un dernier tour et sauvegarde tout */
    public void stop() {
        if (listener != null) {
            listener.close();
        }
        running = false;
        if (thread != null) {
            try {
                thread.join(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public void run() {
        long next = System.nanoTime();
        try {
            while (running) {
                tick();
                next += (long) (TICK * 1e9);
                long wait = next - System.nanoTime();
                if (wait > 0) {
                    LockSupport.parkNanos(wait);
                } else if (wait < -1_000_000_000L) {
                    next = System.nanoTime();
                }
            }
            tick();
        } catch (Throwable t) {
            System.err.println("[serveur] Erreur : " + t);
            t.printStackTrace();
        } finally {
            saveAll();
            for (Session session : sessions) {
                session.connection.send(new Message.Disconnect("Le serveur s'est arrêté"));
                session.connection.close();
            }
            System.out.println("[serveur] Arrêté");
        }
    }
    
    private void tick() {
        ticks++;
        world.setTick(ticks);
        Connection connection;
        while ((connection = incoming.poll()) != null) {
            sessions.add(new Session(connection, nextPlayerId++));
        }

        for (Session session : sessions) {
            Message message;
            while ((message = session.connection.poll()) != null) {
                handle(session, message);
            }
            if (session.connection.isOpen() && session.connection.silentSeconds() > TIMEOUT_SECONDS) {
                System.out.println("[serveur] " + displayName(session) + " ne répond plus depuis "
                        + (int) TIMEOUT_SECONDS + " s : déconnecté");
                session.connection.abort();
            }
        }
        // Pour les clients qui s'en vont, on sauvegarde leur joueur une dernière fois.
        Iterator<Session> it = sessions.iterator();
        while (it.hasNext()) {
            Session session = it.next();
            if (!session.connection.isOpen()) {
                savePlayer(session);
                it.remove();
                if (session.announced) {
                    broadcast(new Message.PlayerLeft(session.id), session);
                }
                if (session.welcomed) {
                    chat("", session.name + " est parti");
                }
            }
        }

        String said;
        while ((said = consoleMessages.poll()) != null) {
            chat("", "[Serveur] " + said);
        }

        regenerate();
        items.tick(sessions, TICK);
        mobs.tick(sessions, TICK, DayCycle.dayLightAt(time), ticks);
        for (Session session : sessions) {
            if (session.moved && session.announced) {
                PlayerSave.State s = session.state;
                broadcast(new Message.PlayerUpdate(session.id, s.x(), s.y(), s.z(), s.yaw(), s.pitch()), session);
            }
            session.moved = false;
        }
        time += TICK * timeSpeed() / DayCycle.DAY_LENGTH;
        time -= Math.floor(time);
        if (ticks % TIME_SYNC_TICKS == 0) {
            broadcast(new Message.TimeSync(time, timeSpeed()), null);
        }
        if (ticks % AUTOSAVE_TICKS == 0) {
            saveAll();
            world.unloadUnused();
        }
    }

    private double timeSpeed() {
        for (Session session : sessions) {
            if (session.fastTime) {
                return FAST_TIME_SPEED;
            }
        }
        return 1;
    }

    private void handle(Session session, Message message) {
        if (message instanceof Message.Hello hello) {
            if (!session.welcomed) {
                welcome(session, hello);
            }
        } else if (!session.welcomed) {
            return; // rien n'est accepté avant le message Hello
        } else if (message instanceof Message.PlayerMove move) {
            PlayerSave.State old = session.state;
            session.state = new PlayerSave.State(move.x(), move.y(), move.z(), move.yaw(), move.pitch(),
                    old != null && old.flying(), old != null && old.noclip());
            session.moved = true;
            if (!session.announced && !session.dead) {
                session.announced = true;
                broadcast(joined(session), session);
            }
            sendEditsAround(session, move.x(), move.z());
        } else if (message instanceof Message.PlayerSnapshot snapshot) {
            session.state = snapshot.state();
            if (!session.dead && !session.inventory.fromBytes(snapshot.inventory())) {
                System.err.println("[serveur] Inventaire de " + session.name + " illisible");
            }
        } else if (message instanceof Message.SetBlock set) {
            if ((set.block() & 0xFF) < Block.count() && set.y() >= 0 && set.y() < Chunk.HEIGHT) {
                Block block = Block.byId(set.block());
                Block old = world.block(set.x(), set.y(), set.z());
                edits.record(set.x(), set.y(), set.z(), block);
                world.setBlock(set.x(), set.y(), set.z(), block);
                broadcast(new Message.BlockChanged(set.x(), set.y(), set.z(), set.block()), session);
                boolean broken = block == Block.AIR || (block == Block.WATER && old == Block.ICE); // la glace fond en eau
                if (broken && old != Block.AIR && old != Block.WATER) {
                    items.spawnFromBlock(old, set.x(), set.y(), set.z());
                }
            }
        } else if (message instanceof Message.Swing) {
            if (session.announced && !session.dead) {
                broadcast(new Message.EntityEvent(session.id, false, Message.EntityEvent.SWING), session);
            }
        } else if (message instanceof Message.AttackMob attack) {
            mobs.attack(session, attack.id(), ticks);
        } else if (message instanceof Message.Respawn) {
            if (session.dead) {
                session.dead = false;
                session.health = Player.MAX_HEALTH;
                session.connection.send(new Message.PlayerHealth(session.health, 0, 0, 0));
            }
        } else if (message instanceof Message.TossItem toss) {
            if ((toss.block() & 0xFF) < Block.count() && toss.block() != Block.AIR.id()
                    && toss.count() >= 1 && toss.count() <= Inventory.MAX_STACK) {
                items.toss(Block.byId(toss.block()), toss.count(), toss.x(), toss.y(), toss.z(),
                        toss.dx(), toss.dy(), toss.dz());
            }
        } else if (message instanceof Message.TimeSpeed speed) {
            session.fastTime = speed.fast();
            broadcast(new Message.TimeSync(time, timeSpeed()), null);
        } else if (message instanceof Message.ChatSend send) {
            String text = cleanChat(send.text());
            if (!text.isEmpty()) {
                chat(session.name, text);
            }
        } else if (message instanceof Message.Bye) {
            session.connection.close();
        } else {
            System.err.println("[serveur] Message inattendu d'un client : " + message);
        }
    }

    private void welcome(Session session, Message.Hello hello) {
        if (hello.version() != MessageCodec.PROTOCOL_VERSION) {
            refuse(session, "Version différente : le serveur a la version " + MessageCodec.PROTOCOL_VERSION
                    + ", toi la " + hello.version() + ". Recompile le jeu des deux côtés.");
            return;
        }
        int players = 0;
        for (Session other : sessions) {
            if (other.welcomed) {
                players++;
            }
        }
        if (players >= MAX_PLAYERS) {
            refuse(session, "Le serveur est plein (" + MAX_PLAYERS + " joueurs)");
            return;
        }
        session.name = uniqueName(cleanName(hello.name()));
        session.save = new PlayerSave(directory.resolve("players").resolve(session.name + ".dat"));
        PlayerSave.State saved = session.save.load(session.inventory);
        Path legacy = directory.resolve("player.dat");
        if (saved == null && Files.isRegularFile(legacy)) {
            saved = new PlayerSave(legacy).load(session.inventory);
        }
        session.state = saved;
        session.welcomed = true;
        session.connection.send(new Message.Welcome(session.id, seed, time, saved, session.inventory.toBytes()));
        session.connection.send(new Message.PlayerHealth(session.health, 0, 0, 0));
        items.sendAllTo(session);
        mobs.sendAllTo(session);
        for (Session other : sessions) {
            if (other != session && other.announced) {
                session.connection.send(joined(other));
            }
        }
        System.out.println("[serveur] " + session.name + " a rejoint la partie");
        chat("", session.name + " a rejoint la partie");
    }

    /** Un joueur se prend un coup. */
    private void hurtPlayer(Session victim, int amount, double knockX, double knockY, double knockZ, String cause) {
        if (victim.dead || ticks - victim.lastHurtTick < INVULNERABLE_TICKS) {
            return;
        }
        victim.lastHurtTick = ticks;
        victim.health = Math.max(0, victim.health - amount);
        victim.connection.send(new Message.PlayerHealth(victim.health, (float) knockX, (float) knockY, (float) knockZ));
        if (victim.announced) {
            broadcast(new Message.EntityEvent(victim.id, false, Message.EntityEvent.PUNCHED), victim);
        }
        if (victim.health == 0) {victim.dead = true;
            if (victim.state != null) {
                items.dropAll(victim.inventory, victim.state.x(), victim.state.y(), victim.state.z());
            }
            if (victim.announced) {
                victim.announced = false;
                broadcast(new Message.EntityEvent(victim.id, false, Message.EntityEvent.DIED), victim);
            }
            chat("", victim.name + " a été tué par " + cause);
        }
    }

    /** Les joueurs récupèrent de la vie s'ils ne prennent pas de coup */
    private void regenerate() {
        if (ticks % REGEN_INTERVAL_TICKS != 0) {
            return;
        }
        for (Session session : sessions) {
            if (session.welcomed && !session.dead && session.health < Player.MAX_HEALTH
                    && ticks - session.lastHurtTick > REGEN_DELAY_TICKS) {
                session.health++;
                session.connection.send(new Message.PlayerHealth(session.health, 0, 0, 0));
            }
        }
    }

    /** Une ligne de chat pour tous les joueurs, recopiée dans le terminal. */
    private void chat(String from, String text) {
        System.out.println(from.isEmpty() ? "[chat] " + text : "[chat] <" + from + "> " + text);
        broadcast(new Message.Chat(from, text), null);
    }

    /** Sans caractères de contrôle, sans espaces autour, et pas trop long. */
    private static String cleanChat(String text) {
        StringBuilder clean = new StringBuilder();
        text.codePoints().filter(c -> !Character.isISOControl(c)).limit(MAX_CHAT_LENGTH)
                .forEach(clean::appendCodePoint);
        return clean.toString().trim();
    }

    private static Message.PlayerJoined joined(Session session) {
        PlayerSave.State s = session.state;
        return new Message.PlayerJoined(session.id, session.name, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
    }

    /** Pseudo limité aux lettres, chiffres, "_" et "-", 16 caractères max. */
    private String cleanName(String name) {
        String clean = name == null ? "" : name.replaceAll("[^A-Za-z0-9_-]", "");
        if (clean.isEmpty()) {
            clean = "Joueur";
        }
        return clean.length() > 16 ? clean.substring(0, 16) : clean;
    }

    /** Deux joueurs ne peuvent pas avoir le même pseudo */
    private String uniqueName(String name) {
        String candidate = name;
        for (int n = 2; taken(candidate); n++) {
            candidate = name + n;
        }
        return candidate;
    }

    private boolean taken(String name) {
        for (Session session : sessions) {
            if (name.equals(session.name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Envoie au client les modifications des chunks proches qu'il n'a pas encore reçues.
     */
    private void sendEditsAround(Session session, double x, double z) {
        long cx = (long) Math.floor(x) >> Chunk.SIZE_BITS;
        long cz = (long) Math.floor(z) >> Chunk.SIZE_BITS;
        if (cx == session.chunkX && cz == session.chunkZ) {
            return;
        }
        session.chunkX = cx;
        session.chunkZ = cz;
        for (int dz = -EDIT_RADIUS; dz <= EDIT_RADIUS; dz++) {
            for (int dx = -EDIT_RADIUS; dx <= EDIT_RADIUS; dx++) {
                if (dx * dx + dz * dz > EDIT_RADIUS * EDIT_RADIUS) {
                    continue;
                }
                int chunkX = (int) (cx + dx);
                int chunkZ = (int) (cz + dz);
                long key = Chunk.key(chunkX, chunkZ);
                if (session.sentChunks.add(key) && edits.hasEdits(chunkX, chunkZ)) {
                    Map<Integer, Byte> chunkEdits = edits.chunkEdits(chunkX, chunkZ);
                    int[] indices = new int[chunkEdits.size()];
                    byte[] blocks = new byte[chunkEdits.size()];
                    int i = 0;
                    for (Map.Entry<Integer, Byte> edit : chunkEdits.entrySet()) {
                        indices[i] = edit.getKey();
                        blocks[i] = edit.getValue();
                        i++;
                    }
                    session.connection.send(new Message.ChunkEdits(chunkX, chunkZ, indices, blocks));
                }
            }
        }
    }

    /** À tous les clients accueillis, sauf except. */
    private void broadcast(Message message, Session except) {
        for (Session session : sessions) {
            if (session != except && session.welcomed) {
                session.connection.send(message);
            }
        }
    }

    /** Explique au client pourquoi il n'est pas accepté, puis ferme la liaison. */
    private void refuse(Session session, String reason) {
        System.out.println("[serveur] Connexion refusée (" + displayName(session) + ") : " + reason);
        session.connection.send(new Message.Disconnect(reason));
        session.connection.close();
    }

    private static String displayName(Session session) {
        return session.name != null ? session.name : "joueur n°" + session.id;
    }

    private void savePlayer(Session session) {
        if (session.save != null && session.state != null) {
            session.save.save(session.state, session.inventory);
        }
    }

    private void saveAll() {
        int saved = edits.saveDirty();
        if (saved > 0 && !running) {
            System.out.println("[serveur] " + saved + " chunk(s) modifié(s) sauvegardé(s)");
        }
        for (Session session : sessions) {
            savePlayer(session);
        }
    }
}
