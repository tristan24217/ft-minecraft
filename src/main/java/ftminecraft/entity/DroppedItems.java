package ftminecraft.entity;

import ftminecraft.world.Block;
import ftminecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Gestion de tous les objets tombés au sol. */
public final class DroppedItems {

    private static final int MAX_ITEMS = 512;
    private static final double LIFETIME = 300.0;        // secondes avant disparition
    private static final double BREAK_PICKUP_DELAY = 0.5;
    private static final double THROW_PICKUP_DELAY = 1.5;
    private static final double THROW_SPEED = 6.0;

    // Zone de ramassage autour du corps du joueur, puis vol de l'objet jusqu'à lui.
    private static final double PICKUP_REACH = 1.0;
    private static final double PICKUP_REACH_VERTICAL = 0.5;
    private static final double COLLECT_SPEED = 12.0;
    private static final double COLLECT_DISTANCE = 0.35;

    private final List<DroppedItem> items = new ArrayList<>();
    private final Random random = new Random();

    public List<DroppedItem> all() {
        return Collections.unmodifiableList(items);
    }

    public int count() {
        return items.size();
    }

    /** Fait apparaître l'objet d'un bloc qu'on vient de casser. */
    public void spawnFromBlock(Block block, int x, int y, int z) {
        DroppedItem item = add(block, x + 0.5, y + 0.5 - DroppedItem.SIZE / 2, z + 0.5, BREAK_PICKUP_DELAY);
        item.velocity.set(random.nextDouble() * 2 - 1, 2.5 + random.nextDouble(), random.nextDouble() * 2 - 1);
    }

    /** Jette un objet dans la direction donnée. */
    public void toss(Block block, double x, double y, double z, double dirX, double dirY, double dirZ) {
        DroppedItem item = add(block, x, y, z, THROW_PICKUP_DELAY);
        item.velocity.set(dirX * THROW_SPEED, dirY * THROW_SPEED + 1.5, dirZ * THROW_SPEED);
    }

    private DroppedItem add(Block block, double x, double y, double z, double pickupDelay) {
        if (items.size() >= MAX_ITEMS) {
            items.remove(0); // s'il y a trop d'objets le plus ancien disparaît
        }
        DroppedItem item = new DroppedItem(block, x, y, z, pickupDelay);
        items.add(item);
        return item;
    }

    public void update(World world, Player player, Inventory inventory, double dt) {
        double chestY = player.position.y + Player.HEIGHT * 0.5;

        for (int i = items.size() - 1; i >= 0; i--) {
            DroppedItem item = items.get(i);

            if (item.collecting) {
                // L'objet vole droit vers le joueur puis entre dans l'inventaire.
                double dx = player.position.x - item.position.x;
                double dy = chestY - item.position.y;
                double dz = player.position.z - item.position.z;
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double step = COLLECT_SPEED * dt;
                if (distance <= COLLECT_DISTANCE + step) {
                    if (inventory.add(item.block)) {
                        items.remove(i);
                    } else {
                        item.collecting = false;
                    }
                    continue;
                }
                item.position.add(dx / distance * step, dy / distance * step, dz / distance * step);
                continue;
            }

            item.update(world, dt);
            if (item.age() > LIFETIME || item.position.y < -16) {
                items.remove(i);
            } else if (item.pickupDelay <= 0 && inReach(item, player) && inventory.hasRoomFor(item.block)) {
                item.collecting = true;
                item.velocity.set(0, 0, 0);
            }
        }
    }

    private static boolean inReach(DroppedItem item, Player player) {
        double reach = Player.WIDTH * 0.5 + PICKUP_REACH;
        return Math.abs(item.position.x - player.position.x) < reach
                && Math.abs(item.position.z - player.position.z) < reach
                && item.position.y + DroppedItem.SIZE > player.position.y - PICKUP_REACH_VERTICAL
                && item.position.y < player.position.y + Player.HEIGHT + PICKUP_REACH_VERTICAL;
    }
}
