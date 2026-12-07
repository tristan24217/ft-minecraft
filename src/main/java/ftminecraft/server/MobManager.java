package ftminecraft.server;

import ftminecraft.entity.Player;
import ftminecraft.entity.PlayerSave;
import ftminecraft.net.Message;
import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Apparition des monstres autour des joueurs
 */
final class MobManager {

    private static final int MAX_MOBS = 40;
    private static final int MAX_NEAR_PLAYER = 8;
    private static final double NEAR_DISTANCE = 64;
    private static final double SPAWN_MIN = 24;
    private static final double SPAWN_MAX = 48;
    private static final double DESPAWN_DISTANCE = 96;
    private static final double DETECT_DISTANCE = 32;
    private static final double LOSE_DISTANCE = 40;
    private static final double DETECT_HEIGHT = 12;
    private static final double PERSONAL_SPACE = 1.0;

    // Combat
    private static final double ATTACK_REACH = 1.7; // Portée d'attaque du zombie
    private static final double ATTACK_HEIGHT = 1.5;
    private static final double ATTACK_INTERVAL = 1.0;
    private static final int ZOMBIE_DAMAGE = 3;
    private static final int PLAYER_DAMAGE = 4;
    private static final double PLAYER_REACH = 6.0;
    private static final int MOB_INVULNERABLE_TICKS = 10;
    private static final double KNOCKBACK = 7.0;
    private static final double KNOCKBACK_UP = 5.0;
    private static final int BURN_DAMAGE = 2;
    
    /** Le serveur gère les PV des joueurs. */
    interface PlayerDamage {
        void hurt(Session victim, int amount, double knockX, double knockY, double knockZ, String cause);
    }

    private static final float NIGHT = 0.25f;          // lumière du jour en dessous de laquelle les mobs sortent
    private static final float SUNRISE_FIRST = 0.6f;
    private static final float SUNRISE_LAST = 0.95f;
    private static final int SPAWN_INTERVAL = Server.TICKS_PER_SECOND;

    // Un monstre qui n'a pas beaucoup bougé n'est pas renvoyé.
    private static final double MOVE_THRESHOLD_SQUARED = 0.01 * 0.01;
    private static final double TURN_THRESHOLD = Math.toRadians(1);

    private final ServerWorld world;
    private final Consumer<Message> broadcast;
    private final PlayerDamage damage;
    private final Map<Integer, Mob> mobs = new LinkedHashMap<>();
    private final Random random = new Random();
    private int nextId = 1;

    MobManager(ServerWorld world, Consumer<Message> broadcast, PlayerDamage damage) {
        this.world = world;
        this.broadcast = broadcast;
        this.damage = damage;
    }

    /**
     * Application des dégats du joueur sur le monstre par le serveur
     */
    void attack(Session attacker, int mobId, long tick) {
        Mob mob = mobs.get(mobId);
        PlayerSave.State s = attacker.state;
        if (mob == null || s == null || attacker.dead || tick - mob.lastHurtTick < MOB_INVULNERABLE_TICKS) {
            return;
        }
        double dx = mob.body.position.x - s.x();
        double dy = (mob.body.position.y + 0.9) - (s.y() + Player.EYE_HEIGHT);
        double dz = mob.body.position.z - s.z();
        if (dx * dx + dy * dy + dz * dz > PLAYER_REACH * PLAYER_REACH) {
            return;
        }
        mob.targetId = attacker.id;
        double horizontal = Math.max(1e-6, Math.hypot(dx, dz));
        mob.body.knockback(dx / horizontal * KNOCKBACK, KNOCKBACK_UP, dz / horizontal * KNOCKBACK);
        if (hurtMob(mob, PLAYER_DAMAGE, tick, true)) {
            mobs.remove(mob.id);
        }
    }

    /**
     * Le monstre perd des points de vie et rougit chez tout le monde.
     */
    private boolean hurtMob(Mob mob, int amount, long tick, boolean punched) {
        mob.lastHurtTick = tick;
        mob.health -= amount;
        broadcast.accept(new Message.EntityEvent(mob.id, true,
                punched ? Message.EntityEvent.PUNCHED : Message.EntityEvent.HURT));
        if (mob.health > 0) {
            return false;
        }
        broadcast.accept(new Message.EntityEvent(mob.id, true, Message.EntityEvent.DIED));
        return true;
    }

    /** Rien au-dessus de sa tête jusqu'au ciel. */
    private boolean underOpenSky(Mob mob) {
        int x = (int) Math.floor(mob.body.position.x);
        int z = (int) Math.floor(mob.body.position.z);
        for (int y = (int) Math.floor(mob.body.eyeY()); y < Chunk.HEIGHT; y++) {
            Block block = world.block(x, y, z);
            if (block != Block.AIR && !block.plant) {
                return false;
            }
        }
        return true;
    }

    int count() {
        return mobs.size();
    }

    /** Les monstres déjà là pour un joueur qui arrive. */
    void sendAllTo(Session session) {
        for (Mob mob : mobs.values()) {
            session.connection.send(spawnMessage(mob));
            if (mob.burning) {
                session.connection.send(new Message.EntityEvent(mob.id, true, Message.EntityEvent.BURNING));
            }
        }
    }

    void tick(List<Session> sessions, double dt, float daylight, long tick) {
        if (daylight < NIGHT && tick % SPAWN_INTERVAL == 0) {
            for (Session session : sessions) {
                if (session.announced && session.state != null && mobs.size() < MAX_MOBS
                        && countNear(session.state) < MAX_NEAR_PLAYER) {
                    trySpawnAround(session.state, sessions);
                }
            }
        }

        Iterator<Mob> it = mobs.values().iterator();
        while (it.hasNext()) {
            Mob mob = it.next();
            if (nearestPlayer(mob.body.position.x, mob.body.position.z, sessions) > DESPAWN_DISTANCE) {
                it.remove();
                broadcast.accept(new Message.MobRemoved(mob.id));
                continue;
            }
            world.ensureAround(mob.body.position.x, mob.body.position.z);
            if (tick % Server.TICKS_PER_SECOND == mob.id % Server.TICKS_PER_SECOND) {
                if (!mob.burning && daylight > mob.sunriseLimit && underOpenSky(mob)) {
                    mob.burning = true;
                    broadcast.accept(new Message.EntityEvent(mob.id, true, Message.EntityEvent.BURNING));
                }
                if (mob.burning && hurtMob(mob, BURN_DAMAGE, tick, false)) {
                    it.remove();
                    continue;
                }
            }
            Session target = chooseTarget(mob, sessions);
            if (target != null) {
                mob.targetId = target.id;
                double[] push = personalSpace(mob);
                mob.chase(target.state, push[0], push[1], random, dt);
                strike(mob, target, dt);
            } else {
                mob.targetId = -1;
                mob.wander(random, dt);
            }
            mob.body.update(world.world(), mob.controls, dt);

            if (mob.body.position.distanceSquared(mob.sentPosition) > MOVE_THRESHOLD_SQUARED
                    || Math.abs(Mob.wrapAngle(mob.yaw - mob.sentYaw)) > TURN_THRESHOLD
                    || Math.abs(mob.pitch - mob.sentPitch) > TURN_THRESHOLD) {
                mob.sentPosition.set(mob.body.position);
                mob.sentYaw = mob.yaw;
                mob.sentPitch = mob.pitch;
                broadcast.accept(new Message.MobMoved(mob.id, mob.body.position.x, mob.body.position.y,
                        mob.body.position.z, mob.yaw, mob.pitch));
            }
        }
    }

    /** Un essai d'apparition à une distance au hasard de ce joueur, sur un sol où il y a la place. */
    private void trySpawnAround(PlayerSave.State player, List<Session> sessions) {
        double angle = random.nextDouble() * 2 * Math.PI;
        double distance = SPAWN_MIN + random.nextDouble() * (SPAWN_MAX - SPAWN_MIN);
        int x = (int) Math.floor(player.x() + Math.cos(angle) * distance);
        int z = (int) Math.floor(player.z() + Math.sin(angle) * distance);
        if (nearestPlayer(x + 0.5, z + 0.5, sessions) < SPAWN_MIN) {
            return;
        }
        int y = groundY(x, z);
        if (y < 0) {
            return;
        }
        Mob mob = new Mob(nextId++, Mob.Type.ZOMBIE, x + 0.5, y, z + 0.5, (float) (random.nextDouble() * 2 * Math.PI),
                SUNRISE_FIRST + random.nextFloat() * (SUNRISE_LAST - SUNRISE_FIRST));
        mobs.put(mob.id, mob);
        broadcast.accept(spawnMessage(mob));
    }

    /**
     * Hauteur où poser des pieds en (x, z)
     */
    private int groundY(int x, int z) {
        world.ensureAround(x + 0.5, z + 0.5);
        for (int y = Chunk.HEIGHT - 3; y > 0; y--) {
            Block block = world.block(x, y, z);
            if (block == Block.AIR || block.plant) {
                continue;
            }
            if (!block.isSolid() || block == Block.CACTUS || block.name().endsWith("_LEAVES")) {
                return -1;
            }
            return y + 1;
        }
        return -1;
    }

    /** Le zombie frappe sa cible */
    private void strike(Mob mob, Session target, double dt) {
        mob.attackCooldown -= dt;
        PlayerSave.State s = target.state;
        double dx = s.x() - mob.body.position.x;
        double dz = s.z() - mob.body.position.z;
        double distance = Math.hypot(dx, dz);
        if (mob.attackCooldown > 0 || distance > ATTACK_REACH
                || Math.abs(s.y() - mob.body.position.y) > ATTACK_HEIGHT) {
            return;
        }
        mob.attackCooldown = ATTACK_INTERVAL;
        broadcast.accept(new Message.EntityEvent(mob.id, true, Message.EntityEvent.SWING));
        distance = Math.max(1e-6, distance);
        damage.hurt(target, ZOMBIE_DAMAGE, dx / distance * KNOCKBACK, KNOCKBACK_UP, dz / distance * KNOCKBACK,
                "un zombie");
    }

    private static Session chooseTarget(Mob mob, List<Session> sessions) {
        Session best = null;
        double bestDistance = DETECT_DISTANCE;
        for (Session session : sessions) {
            if (!session.announced || session.state == null || session.dead || !session.connection.isOpen()) {
                continue;
            }
            double distance = Math.hypot(session.state.x() - mob.body.position.x, session.state.z() - mob.body.position.z);
            if (Math.abs(session.state.y() - mob.body.position.y) > DETECT_HEIGHT) {
                continue;
            }
            if (session.id == mob.targetId && distance < LOSE_DISTANCE) {
                return session;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = session;
            }
        }
        return best;
    }

    /** Écarte ce monstre de ses voisins trop proches. */
    private double[] personalSpace(Mob mob) {
        double pushX = 0;
        double pushZ = 0;
        for (Mob other : mobs.values()) {
            if (other == mob) {
                continue;
            }
            double dx = mob.body.position.x - other.body.position.x;
            double dz = mob.body.position.z - other.body.position.z;
            double distance = Math.hypot(dx, dz);
            if (distance < PERSONAL_SPACE && distance > 1e-6) {
                double strength = 1.5 * (PERSONAL_SPACE - distance) / PERSONAL_SPACE;
                pushX += dx / distance * strength;
                pushZ += dz / distance * strength;
            }
        }
        return new double[] {pushX, pushZ};
    }

    private int countNear(PlayerSave.State player) {
        int count = 0;
        for (Mob mob : mobs.values()) {
            double dx = mob.body.position.x - player.x();
            double dz = mob.body.position.z - player.z();
            if (dx * dx + dz * dz < NEAR_DISTANCE * NEAR_DISTANCE) {
                count++;
            }
        }
        return count;
    }

    /** Distance horizontale au joueur le plus proche. */
    private static double nearestPlayer(double x, double z, List<Session> sessions) {
        double best = Double.POSITIVE_INFINITY;
        for (Session session : sessions) {
            if (session.welcomed && session.state != null) {
                best = Math.min(best, Math.hypot(session.state.x() - x, session.state.z() - z));
            }
        }
        return best;
    }

    private static Message.MobSpawned spawnMessage(Mob mob) {
        return new Message.MobSpawned(mob.id, (byte) mob.type.ordinal(), mob.body.position.x, mob.body.position.y,
                mob.body.position.z, mob.yaw, mob.pitch);
    }
}
