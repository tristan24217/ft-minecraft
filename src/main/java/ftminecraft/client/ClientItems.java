package ftminecraft.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3d;

import ftminecraft.entity.DroppedItem;
import ftminecraft.entity.Player;
import ftminecraft.world.Block;

/**
 * Les objets au sol tels que les voit ce client.
 */
public final class ClientItems {
    
    private static final double SMOOTHING = 15;
    private static final double TELEPORT_DISTANCE = 4;
    private static final double COLLECT_SPEED = 12;
    private static final double COLLECT_DISTANCE = 0.35;
    private static final double COLLECT_TIMEOUT = 0.5;

    private static final class Entry {
        final DroppedItem item;
        final Vector3d target = new Vector3d();
        boolean collecting;
        int collector;
        double collectTime;

        Entry(DroppedItem item) {
            this.item = item;
            target.set(item.position);
        }
    }

    private final Map<Integer, Entry> entries = new LinkedHashMap<>();
    private final List<DroppedItem> visible = new ArrayList<>();
    private final Vector3d chest = new Vector3d();

    public void spawned(int id, Block block, int count, double x, double y, double z) {
        entries.put(id, new Entry(new DroppedItem(id, block, count, x, y, z, 0)));
    }

    public void moved(int id, double x, double y, double z) {
        Entry entry = entries.get(id);
        if (entry != null && !entry.collecting) {
            entry.target.set(x, y, z);
        }
    }

    public void removed(int id) {
        entries.remove(id);
    }

    public void countChanged(int id, int count) {
        Entry entry = entries.get(id);
        if (entry != null) {
            entry.item.count = count;
        }
    }

    public void collected(int id, int playerId) {
        Entry entry = entries.get(id);
        if (entry != null) {
            entry.collecting = true;
            entry.collector = playerId;
        }
    }

    /** Fait avancer les objets. */
    public void update(double dt, int myId, Vector3d myPosition, Map<Integer, RemotePlayer> others) {
        Iterator<Entry> it = entries.values().iterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            DroppedItem item = entry.item;
            item.ageBy(dt);
            if (entry.collecting) {
                Vector3d feet = myPosition;
                if (entry.collector != myId) {
                    RemotePlayer other = others.get(entry.collector);
                    feet = other == null ? null : other.position;
                }
                entry.collectTime += dt;
                if (feet == null || entry.collectTime > COLLECT_TIMEOUT) {
                    it.remove();
                    continue;
                }
                chest.set(feet.x, feet.y + Player.HEIGHT * 0.5, feet.z);
                double distance = item.position.distance(chest);
                double step = COLLECT_SPEED * dt;
                if (distance <= COLLECT_DISTANCE + step) {
                    it.remove();
                    continue;
                }
                item.position.lerp(chest, step / distance);
            } else if (item.position.distance(entry.target) > TELEPORT_DISTANCE) {
                item.position.set(entry.target);
            } else {
                item.position.lerp(entry.target, 1 - Math.exp(-SMOOTHING * dt));
            }
        }
    }

    /** Les objets à dessiner */
    public List<DroppedItem> all() {
        visible.clear();
        for (Entry entry : entries.values()) {
            visible.add(entry.item);
        }
        return Collections.unmodifiableList(visible);
    }

    public int count() {
        return entries.size();
    }
}
