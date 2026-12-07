package ftminecraft.entity;

import org.joml.Vector3d;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;

/**
 * Un bloc tombé au sol, en attente d'être ramassé
 */
public final class DroppedItem {
    
    public static final double SIZE = 0.25;
    private static final double HALF = SIZE / 2;

    private static double GRAVITY = 20.0;
    private static double TERMINAL_SPEED = 40.0;
    private static double GROUND_FRICTION = 10.0;
    private static double WATER_DRAG = 3.0;
    private static double BUOYANCY = 6.0;
    private static double FLOAT_SPEED = 1.2;
    private static double UNSTUCK_SPEED = 3.0;
    private static double MAX_STEP_DISTANCE = 0.1;
    private static double EPSILON = 1.0e-6;

    public final int id;        // numéro donné par le serveur, le même chez tous les clients
    public final Block block;
    public int count;
    public final Vector3d position = new Vector3d();
    public final Vector3d velocity = new Vector3d();

    private double pickupDelay; // secondes avant de pouvoir être ramassé
    private double age;
    private boolean onGround;

    public DroppedItem(int id, Block block, int count, double x, double y, double z, double pickupDelay) {
        this.id = id;
        this.block = block;
        this.count = count;
        this.position.set(x, y, z);
        this.pickupDelay = pickupDelay;
    }

    /** Secondes écoulées depuis l'apparition. */
    public double age() { return age; }

    public boolean canBePickedUp() { return pickupDelay <= 0; }
    public boolean isOnGround() { return onGround; }

    public void ageBy(double dt) {
        age += dt;
    }

    public void update(World world, double dt) {
        age += dt;
        pickupDelay -= dt;

        int blockX = (int) Math.floor(position.x);
        int blockZ = (int) Math.floor(position.z);
        if (world.chunk(blockX >> Chunk.SIZE_BITS, blockZ >> Chunk.SIZE_BITS) == null) {
            return;
        }

        Block around = Block.byId(world.blockId(blockX, (int) Math.floor(position.y + HALF), blockZ));
        if (around.isSolid()) {
            velocity.set(0, 0, 0);
            position.y += UNSTUCK_SPEED * dt;
            return;
        }
        if (around == Block.WATER) {
            double drag = Math.exp(-WATER_DRAG * dt);
            velocity.mul(drag);
            velocity.y = Math.min(velocity.y + BUOYANCY * dt, FLOAT_SPEED);
        } else {
            velocity.y = Math.max(velocity.y - GRAVITY * dt, -TERMINAL_SPEED);
        }
        if (onGround) {
            double friction = Math.exp(-GROUND_FRICTION * dt);
            velocity.x *= friction;
            velocity.z *= friction;
        }

        double fastest = Math.max(Math.abs(velocity.x), Math.max(Math.abs(velocity.y), Math.abs(velocity.z)));
        int steps = Math.max(1, (int) Math.ceil(fastest * dt / MAX_STEP_DISTANCE));
        double stepTime = dt / steps;
        onGround = false;
        for (int i = 0; i < steps; i++) {
            moveX(world, velocity.x * stepTime);
            moveZ(world, velocity.z * stepTime);
            moveY(world, velocity.y * stepTime);
        }
    }

    private void moveX(World world, double distance) {
        position.x += distance;
        if (distance != 0 && collides(world)) {
            position.x = distance > 0
                    ? Math.floor(position.x + HALF) - HALF - EPSILON
                    : Math.floor(position.x - HALF) + 1 + HALF + EPSILON;
            velocity.x = 0;
        }
    }

    private void moveZ(World world, double distance) {
        position.z += distance;
        if (distance != 0 && collides(world)) {
            position.z = distance > 0
                    ? Math.floor(position.z + HALF) - HALF - EPSILON
                    : Math.floor(position.z - HALF) + 1 + HALF + EPSILON;
            velocity.z = 0;
        }
    }

    private void moveY(World world, double distance) {
        position.y += distance;
        if (distance != 0 && collides(world)) {
            if (distance < 0) {
                position.y = Math.floor(position.y) + 1;
                onGround = true;
            } else {
                position.y = Math.floor(position.y + SIZE) - SIZE - EPSILON;
            }
            velocity.y = 0;
        }
    }

    /** La boîte de l'objet touche-t-elle un bloc solide ? */
    private boolean collides(World world) {
        int minX = (int) Math.floor(position.x - HALF);
        int maxX = (int) Math.floor(position.x + HALF);
        int minY = (int) Math.floor(position.y);
        int maxY = (int) Math.floor(position.y + SIZE - EPSILON);
        int minZ = (int) Math.floor(position.z - HALF);
        int maxZ = (int) Math.floor(position.z + HALF);
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (Block.byId(world.blockId(x, y, z)).isSolid()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
