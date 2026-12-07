package ftminecraft.server;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

import org.joml.Vector3d;

import ftminecraft.entity.DroppedItem;
import ftminecraft.entity.Inventory;
import ftminecraft.entity.Player;
import ftminecraft.entity.PlayerSave;
import ftminecraft.net.Message;
import ftminecraft.world.Block;

/**
 * Gestion des objets tombés au sol
 */
final class ItemManager {
    
    private static final int MAX_ITEMS = 512;
    private static final double LIFETIME = 300.0; // secondes avant disparition
    private static final double BREAK_PICKUP_DELAY = 0.5;
    private static final double THROW_PICKUP_DELAY = 1.5;
    private static final double THROW_SPEED = 6.0;
    private static final double BREAK_SPREAD = 0.25;
    private static final double BREAK_SIDE_SPEED = 2.0;
    private static final double BREAK_UP_SPEED = 4.0;
    private static final double DEATH_PICKUP_DELAY = 2.0;
    private static final double DEATH_SPREAD = 2.5;

    // Zone de ramassage autour du corps du joueur
    private static final double PICKUP_REACH = 1.0;
    private static final double PICKUP_REACH_VERTICAL = 0.5;

    private static final double MOVE_THRESHOLD_SQUARED = 0.01 * 0.01;
    // Regroupement de deux piles du même bloc si elles sont proches.
    private static final double MERGE_REACH = 0.75;
    private static final double MERGE_REACH_VERTICAL = 0.5;
    private static final int MERGE_INTERVAL_TICKS = 5;

    private record Rest(DroppedItem item, int count) {}

    private static final class Entry {
        final DroppedItem item;
        final Vector3d sent = new Vector3d();

        Entry(DroppedItem item) {
            this.item = item;
            sent.set(item.position);
        }
    }

    private final ServerWorld world;
    private final Consumer<Message> broadcast;
    private final Map<Integer, Entry> items = new LinkedHashMap<>();
    private final Random random = new Random();
    private int nextId = 1;
    private int ticks;

    ItemManager(ServerWorld world, Consumer<Message> broadcast) {
        this.world = world;
        this.broadcast = broadcast;
    }

    int count() {
        return items.size();
    }

    /** Saut d'un bloc qu'on vient de casser. */
    void spawnFromBlock(Block block, int x, int y, int z) {
        DroppedItem item = add(block, 1, x + 0.5 + between(-BREAK_SPREAD, BREAK_SPREAD),
                y + 0.5 - DroppedItem.SIZE / 2, z + 0.5 + between(-BREAK_SPREAD, BREAK_SPREAD), BREAK_PICKUP_DELAY);
        item.velocity.set(between(-BREAK_SIDE_SPEED, BREAK_SIDE_SPEED), BREAK_UP_SPEED,
                between(-BREAK_SIDE_SPEED, BREAK_SIDE_SPEED));
    }

    private double between(double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    /** Jet d'un objet dans une direction. */
    void toss(Block block, int count, double x, double y, double z, double dirX, double dirY, double dirZ) {
        double length = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (!(length > 1e-6)) {
            dirX = 0;
            dirY = 1;
            dirZ = 0;
            length = 1;
        }
        DroppedItem item = add(block, count, x, y, z, THROW_PICKUP_DELAY);
        item.velocity.set(dirX / length * THROW_SPEED, dirY / length * THROW_SPEED + 1.5, dirZ / length * THROW_SPEED);
    }

    /** Tout l'inventaire d'un joueur mort, pile par pile, éparpillé autour de (x, y, z). */
    void dropAll(Inventory inventory, double x, double y, double z) {
        for (int i = 0; i < Inventory.SIZE; i++) {
            Block block = inventory.block(i);
            if (block != null) {
                DroppedItem item = add(block, inventory.count(i), x, y + 1.0, z, DEATH_PICKUP_DELAY);
                double angle = random.nextDouble() * Math.PI * 2;
                double speed = random.nextDouble() * DEATH_SPREAD;
                item.velocity.set(Math.cos(angle) * speed, 3 + random.nextDouble() * 2, Math.sin(angle) * speed);
            }
        }
        inventory.clear();
    }

    private DroppedItem add(Block block, int count, double x, double y, double z, double pickupDelay) {
        if (items.size() >= MAX_ITEMS) {
            // Disparition de l'objet le plus ancien
            Iterator<Entry> oldest = items.values().iterator();
            int id = oldest.next().item.id;
            oldest.remove();
            broadcast.accept(new Message.ItemRemoved(id));
        }
        world.ensureAround(x, z);
        DroppedItem item = new DroppedItem(nextId++, block, count, x, y, z, pickupDelay);
        items.put(item.id, new Entry(item));
        broadcast.accept(new Message.ItemSpawned(item.id, block.id(), count, x, y, z));
        return item;
    }

    /** Envoi des objets déjà au sol, pour un nouveau joueur. */
    void sendAllTo(Session session) {
        for (Entry entry : items.values()) {
            DroppedItem item = entry.item;
            session.connection.send(new Message.ItemSpawned(item.id, item.block.id(), item.count,
                    item.position.x, item.position.y, item.position.z));
        }
    }

    void tick(List<Session> sessions, double dt) {
        List<Rest> rests = new ArrayList<>();
        Iterator<Entry> it = items.values().iterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            DroppedItem item = entry.item;
            world.ensureAt(item.position.x, item.position.z);
            item.update(world.world(), dt);

            if (item.age() > LIFETIME || item.position.y < -16) {
                it.remove();
                broadcast.accept(new Message.ItemRemoved(item.id));
                continue;
            }
            if (item.canBePickedUp()) {
                Session collector = collector(item, sessions);
                if (collector != null) {
                    int taken = collector.inventory.add(item.block, item.count);
                    it.remove();
                    broadcast.accept(new Message.ItemCollected(item.id, collector.id, item.block.id(), taken));
                    if (taken < item.count) {
                        rests.add(new Rest(item, item.count - taken));
                    }
                    continue;
                }
            }
            if (item.position.distanceSquared(entry.sent) > MOVE_THRESHOLD_SQUARED) {
                entry.sent.set(item.position);
                broadcast.accept(new Message.ItemMoved(item.id, item.position.x, item.position.y, item.position.z));
            }
        }
        for (Rest rest : rests) {
            DroppedItem old = rest.item();
            DroppedItem item = add(old.block, rest.count(), old.position.x, old.position.y, old.position.z, 0);
            item.velocity.set(old.velocity);
        }
        if (++ticks % MERGE_INTERVAL_TICKS == 0) {
            mergeStacks();
        }
    }

    /**
     * Regroupe les piles voisines du même bloc posées au sol, tant qu'elles ne dépassent pas 64.
     */
    private void mergeStacks() {
        List<DroppedItem> all = new ArrayList<>();
        for (Entry entry : items.values()) {
            all.add(entry.item);
        }
        for (int i = 0; i < all.size(); i++) {
            DroppedItem a = all.get(i);
            for (int j = i + 1; j < all.size() && a.count > 0 && a.count < Inventory.MAX_STACK; j++) {
                DroppedItem b = all.get(j);
                if (b.count == 0 || !canMerge(a, b)) {
                    continue;
                }
                DroppedItem big = a.count >= b.count ? a : b;
                DroppedItem small = big == a ? b : a;
                big.count += small.count;
                small.count = 0;
                items.remove(small.id);
                broadcast.accept(new Message.ItemRemoved(small.id));
                broadcast.accept(new Message.ItemCount(big.id, big.count));
            }
        }
    }

    private static boolean canMerge(DroppedItem a, DroppedItem b) {
        return a.block == b.block && a.isOnGround() && b.isOnGround()
                && a.count + b.count <= Inventory.MAX_STACK
                && Math.abs(a.position.x - b.position.x) < MERGE_REACH
                && Math.abs(a.position.z - b.position.z) < MERGE_REACH
                && Math.abs(a.position.y - b.position.y) < MERGE_REACH_VERTICAL;
    }

    /** Le joueur le plus proche qui peut ramasser l'objet. */
    private static Session collector(DroppedItem item, List<Session> sessions) {
        Session best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Session session : sessions) {
            PlayerSave.State s = session.state;
            if (!session.announced || s == null || session.dead || !session.connection.isOpen() || !inReach(item, s)
                    || !session.inventory.hasRoomFor(item.block)) {
                continue;
            }
            double dx = s.x() - item.position.x;
            double dz = s.z() - item.position.z;
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = session;
            }
        }
        return best;
    }

    private static boolean inReach(DroppedItem item, PlayerSave.State player) {
        double reach = Player.WIDTH * 0.5 + PICKUP_REACH;
        return Math.abs(item.position.x - player.x()) < reach
                && Math.abs(item.position.z - player.z()) < reach
                && item.position.y + DroppedItem.SIZE > player.y() - PICKUP_REACH_VERTICAL
                && item.position.y < player.y() + Player.HEIGHT + PICKUP_REACH_VERTICAL;
    }
}
