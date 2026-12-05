package ftminecraft.entity;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;
import org.joml.Vector3d;

/**
 * Le corps du joueur : une boîte de 0,6 x 1,8 x 0,6 bloc soumise à la gravité et aux collisions.
 */
public final class Player {

    public static final double WIDTH = 0.6;
    public static final double HEIGHT = 1.8;
    public static final double EYE_HEIGHT = 1.62;
    public static final int MAX_HEALTH = 20; // Le joueur a 10 coeurs
    private static final double HALF_WIDTH = WIDTH / 2;
    private static final double SKIN = 1.0e-4;

    public static final double WALK_SPEED = 4.3;
    public static final double SPRINT_FACTOR = 1.7;
    public static final double FLY_FACTOR = 5.0;
    public static final double BOOST_FACTOR = 10.0;

    private static final double GRAVITY = 28.0;
    private static final double TERMINAL_SPEED = 60.0;
    private static final double JUMP_SPEED = 8.4; // saut d'environ 1,25 bloc
    private static final double SWIM_UP_SPEED = 3.0;
    private static final double SINK_SPEED = 3.0;
    private static final double WATER_EXIT_SPEED = 9.2;
    private static final double SWIM_DEPTH = 1.4;
    private static final double MAX_STEP_TIME = 1.0 / 120.0;
    private static final double MAX_STEP_DISTANCE = 0.4;
    private static final double PUSH_DRAG = 6.0;

    /** Ce que le joueur demande pendant une image. */
    public static final class Controls {
        public float forward;   // recule ou avance
        public float right;     // tourne à fauche ou à droite
        public float yaw;       // direction du regard
        public boolean jump;
        public boolean descend; // descend en plein vol
        public boolean sprint;
        public boolean boost;
    }

    public final Vector3d position = new Vector3d();
    public final Vector3d velocity = new Vector3d();
    public final Vector3d push = new Vector3d(); // recul pendant un coup

    private boolean flying;
    private boolean noclip;
    private boolean onGround;
    private boolean swimming;
    private boolean feetInWater;
    private boolean blockedSideways;

    public boolean isFlying() { return flying; }
    public boolean isNoclip() { return noclip; }
    public boolean isOnGround() { return onGround; }
    public boolean isSwimming() { return swimming; }
    /** Calcul du recul après un coup */
    public void knockback(double x, double y, double z) {
        push.x += x;
        push.z += z;
        if (!flying) {
            velocity.y = Math.max(velocity.y, z);
        }
    }
    public boolean isBlockedSideways() { return blockedSideways; }

    public void setFlying(boolean flying) {
        this.flying = flying;
        velocity.set(0, 0, 0);
    }

    /** Outil de test pour traverser les blocs. */
    public void setNoclip(boolean noclip) {
        this.noclip = noclip;
    }

    public void teleport(double x, double y, double z) {
        position.set(x, y, z);
        velocity.set(0, 0, 0);
        onGround = false;
    }

    public double eyeY() {
        return position.y + EYE_HEIGHT;
    }

    public void update(World world, Controls controls, double dt) {
        boolean ghost = flying && noclip;
        if (!ghost) {
            // Tant que le chunk du joueur n'est pas chargé, on attend sans bouger.
            int cx = Math.floorDiv((int) Math.floor(position.x), Chunk.SIZE);
            int cz = Math.floorDiv((int) Math.floor(position.z), Chunk.SIZE);
            if (world.chunk(cx, cz) == null) {
                velocity.set(0, 0, 0);
                return;
            }
            while (collides(world) && position.y < Chunk.HEIGHT) {
                position.y = Math.floor(position.y) + 1;
            }
        }

        double speed = WALK_SPEED;
        if (controls.sprint) speed *= SPRINT_FACTOR;
        if (flying) {
            speed *= FLY_FACTOR;
            if (controls.boost) speed *= BOOST_FACTOR;
        } else if (swimming) {
            speed *= 0.7;
        } else if (feetInWater) {
            speed *= 0.85;
        }
        double forward = controls.forward;
        double right = controls.right;
        double length = Math.sqrt(forward * forward + right * right);
        if (length > 1) {
            forward /= length;
            right /= length;
        }
        double sin = Math.sin(controls.yaw);
        double cos = Math.cos(controls.yaw);
        velocity.x = (forward * sin + right * cos) * speed + push.x;
        velocity.z = (-forward * cos + right * sin) * speed + push.z;
        push.mul(Math.exp(-PUSH_DRAG * dt));
        if (flying) {
            velocity.y = ((controls.jump ? 1 : 0) - (controls.descend ? 1 : 0)) * speed;
        }

        double distance = velocity.length() * dt + 0.5 * GRAVITY * dt * dt;
        int steps = (int) Math.ceil(Math.max(dt / MAX_STEP_TIME, distance / MAX_STEP_DISTANCE));
        steps = Math.max(1, Math.min(steps, 200));
        double h = dt / steps;
        for (int i = 0; i < steps; i++) {
            step(world, controls, h, ghost);
        }

        if (position.y < -64) {
            teleport(position.x, Chunk.HEIGHT, position.z);
        }
    }

    private void step(World world, Controls controls, double h, boolean ghost) {
        if (ghost) {
            position.add(velocity.x * h, velocity.y * h, velocity.z * h);
            return;
        }

        if (!flying) {
            if (swimming) {
                // Dans l'eau : on coule lentement, et la touche de saut fait remonter.
                velocity.y -= GRAVITY * 0.2 * h;
                velocity.y *= Math.exp(-2.5 * h);
                if (controls.jump) {
                    velocity.y = Math.min(velocity.y + 20 * h, SWIM_UP_SPEED);
                    if (blockedSideways) {
                        velocity.y = WATER_EXIT_SPEED;
                    }
                }
                velocity.y = Math.max(velocity.y, -SINK_SPEED);
            } else {
                velocity.y = Math.max(velocity.y - GRAVITY * h, -TERMINAL_SPEED);
                if (controls.jump && onGround) {
                    velocity.y = JUMP_SPEED;
                }
            }
        }

        onGround = false;
        double dy = velocity.y * h;
        position.y += dy;
        boolean hitY = resolve(world, 1, dy);
        if (dy <= 0 && (hitY || standsOnSolid(world))) {
            onGround = true;
            velocity.y = 0;
        } else if (hitY) {
            velocity.y = 0;
        }

        blockedSideways = false;
        double dx = velocity.x * h;
        position.x += dx;
        if (resolve(world, 0, dx)) blockedSideways = true;

        double dz = velocity.z * h;
        position.z += dz;
        if (resolve(world, 2, dz)) blockedSideways = true;

        int blockX = (int) Math.floor(position.x);
        int blockZ = (int) Math.floor(position.z);
        feetInWater = isWater(world, blockX, (int) Math.floor(position.y + 0.2), blockZ);
        swimming = isWater(world, blockX, (int) Math.floor(position.y + SWIM_DEPTH), blockZ);
    }

    /** Y a-t-il un bloc solide à moins d'un millième de bloc sous les pieds ? */
    private boolean standsOnSolid(World world) {
        int below = (int) Math.floor(position.y - 1.0e-3);
        if (below == (int) Math.floor(position.y)) {
            return false;
        }
        int minX = (int) Math.floor(position.x - HALF_WIDTH);
        int maxX = (int) Math.floor(position.x + HALF_WIDTH);
        int minZ = (int) Math.floor(position.z - HALF_WIDTH);
        int maxZ = (int) Math.floor(position.z + HALF_WIDTH);
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                if (isSolid(world, x, below, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Après un déplacement de delta le long d'un axe (0 = x, 1 = y, 2 = z) : si la boîte mord dans des
     * blocs solides, la ramène contre la face du plus proche. Renvoie vrai s'il y a eu contact.
     */
    private boolean resolve(World world, int axis, double delta) {
        if (delta == 0) {
            return false;
        }
        int minX = (int) Math.floor(position.x - HALF_WIDTH);
        int maxX = (int) Math.floor(position.x + HALF_WIDTH);
        int minY = (int) Math.floor(position.y);
        int maxY = (int) Math.floor(position.y + HEIGHT);
        int minZ = (int) Math.floor(position.z - HALF_WIDTH);
        int maxZ = (int) Math.floor(position.z + HALF_WIDTH);

        boolean hit = false;
        double limit = delta > 0 ? Double.MAX_VALUE : -Double.MAX_VALUE;
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (!isSolid(world, x, y, z)) {
                        continue;
                    }
                    hit = true;
                    int block = axis == 0 ? x : axis == 1 ? y : z;
                    limit = delta > 0 ? Math.min(limit, block) : Math.max(limit, block + 1);
                }
            }
        }
        if (!hit) {
            return false;
        }
        if (axis == 1) {
            position.y = delta > 0 ? limit - HEIGHT - SKIN : limit + SKIN;
        } else {
            double edge = delta > 0 ? limit - HALF_WIDTH - SKIN : limit + HALF_WIDTH + SKIN;
            if (axis == 0) {
                position.x = edge;
            } else {
                position.z = edge;
            }
        }
        return true;
    }

    /** La boîte du joueur touche-t-elle un bloc solide ? */
    private boolean collides(World world) {
        int minX = (int) Math.floor(position.x - HALF_WIDTH);
        int maxX = (int) Math.floor(position.x + HALF_WIDTH);
        int minY = (int) Math.floor(position.y);
        int maxY = (int) Math.floor(position.y + HEIGHT);
        int minZ = (int) Math.floor(position.z - HALF_WIDTH);
        int maxZ = (int) Math.floor(position.z + HALF_WIDTH);
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (isSolid(world, x, y, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isSolid(World world, int x, int y, int z) {
        return Block.byId(world.blockId(x, y, z)).isSolid();
    }

    private static boolean isWater(World world, int x, int y, int z) {
        return world.blockId(x, y, z) == Block.WATER.ordinal();
    }

    /* Le corps du joueur occupe-t-il une partie du bloc ? */
    public boolean intersectsBlock(int x, int y, int z) {
        return position.x + HALF_WIDTH > x && position.x - HALF_WIDTH < x + 1
                && position.y + HEIGHT > y && position.y < y + 1
                && position.z + HALF_WIDTH > z && position.z - HALF_WIDTH < z + 1;
    }
}
