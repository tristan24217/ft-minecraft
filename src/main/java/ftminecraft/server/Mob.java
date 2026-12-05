package ftminecraft.server;

import java.util.Random;

import org.joml.Vector3d;

import ftminecraft.entity.Player;
import ftminecraft.entity.PlayerSave;

/**
 * Un monstre géré côté serveur.
 */
final class Mob {
    
    enum Type { ZOMBIE }

    private static final float WALK = 0.55f;
    private static final float CHASE = 0.8f;
    private static final double WANDER_TURN = 4.0;
    private static final double CHASE_TURN = 8.0;
    private static final double GIVE_UP_BLOCKED = 1.0; // Temps contre un mur avant de changer de direction
    private static final double STOP_DISTANCE = 1.3;
    private static final double SIDESTEP_TIME = 1.0;
    private static final float MAX_PITCH = 0.8f;

    final int id;
    final Type type;
    final Player body = new Player();
    final Player.Controls controls = new Player.Controls();
    float yaw;
    float pitch;
    final float sunriseLimit; // disparaît quand la lumière du jour dépasse cette valeur
    boolean burning;
    int targetId = -1;
    int health = 20;
    long lastHurtTick = -1000; // invulnérabilité d'1s
    double attackCooldown; // Temps entre deux attaques

    // Dernier état envoyé aux clients
    final Vector3d sentPosition = new Vector3d();
    float sentYaw;
    float sentPitch;

    private float targetYaw;
    private boolean walking;
    private double stateTime;
    private double blockedTime;
    private double sidestepTime;
    private int sidestepSign;

    Mob(int id, Type type, double x, double y, double z, float yaw, float sunriseLimit) {
        this.id = id;
        this.type = type;
        this.sunriseLimit = sunriseLimit;
        this.yaw = targetYaw = sentYaw = yaw;
        body.teleport(x, y, z);
        sentPosition.set(body.position);
    }

    /** Déplacement du mob au hasard */
    void wander(Random random, double dt) {
        stateTime -= dt;
        if (stateTime <= 0) {
            walking = random.nextDouble() < 0.6;
            stateTime = walking ? 2 + random.nextDouble() * 4 : 1 + random.nextDouble() * 4;
            if (walking) {
                targetYaw = (float) (random.nextDouble() * 2 * Math.PI);
            }
        }
        if (walking && body.isBlockedSideways()) {
            blockedTime += dt;
            if (blockedTime > GIVE_UP_BLOCKED) {
                targetYaw = (float) (random.nextDouble() * 2 * Math.PI);
                blockedTime = 0;
            }
        } else {
            blockedTime = 0;
        }
        pitch *= (float) Math.max(0, 1 - 3 * dt);
        steer(WANDER_TURN, walking ? WALK : 0, dt);
    }

    /**
     * Poursuite du joueur
     */
    void chase(PlayerSave.State target, double pushX, double pushZ, Random random, double dt) {
        double dx = target.x() - body.position.x;
        double dz = target.z() - body.position.z;
        double distance = Math.max(1e-6, Math.hypot(dx, dz));
        walking = distance > STOP_DISTANCE;
        stateTime = 0;

        double dirX = dx / distance + pushX;
        double dirZ = dz / distance + pushZ;
        targetYaw = (float) Math.atan2(dirX, -dirZ);

        if (walking && body.isOnGround() && body.isBlockedSideways()) {
            blockedTime += dt;
            if (blockedTime > GIVE_UP_BLOCKED && sidestepTime <= 0) {
                sidestepTime = SIDESTEP_TIME;
                sidestepSign = random.nextBoolean() ? 1 : -1;
                blockedTime = 0;
            }
        } else {
            blockedTime = 0;
        }
        if (sidestepTime > 0) {
            sidestepTime -= dt;
            targetYaw += (float) (sidestepSign * Math.PI / 2);
        }

        // Il regarde les yeux du joueur
        double rise = (target.y() + Player.EYE_HEIGHT) - body.eyeY();
        pitch = (float) Math.max(-MAX_PITCH, Math.min(MAX_PITCH, Math.atan2(rise, distance)));
        steer(CHASE_TURN, walking ? CHASE : 0, dt);
    }

    private void steer(double turnSpeed, float speed, double dt) {
        double turn = wrapAngle(targetYaw - yaw);
        double maxTurn = turnSpeed * dt;
        yaw = (float) wrapAngle(yaw + Math.max(-maxTurn, Math.min(maxTurn, turn)));

        controls.yaw = yaw;
        controls.forward = speed;
        controls.jump = body.isSwimming() || (speed > 0 && body.isOnGround() && body.isBlockedSideways());
    }

    static double wrapAngle(double angle) {
        return angle - 2 * Math.PI * Math.floor((angle + Math.PI) / (2 * Math.PI));
    }
}
