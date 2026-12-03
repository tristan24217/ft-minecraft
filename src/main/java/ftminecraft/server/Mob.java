package ftminecraft.server;

import java.util.Random;

import org.joml.Vector3d;

import ftminecraft.entity.Player;

/**
 * Un monstre géré côté serveur.
 */
final class Mob {
    
    enum Type { ZOMBIE }

    private static final float WALK = 0.55f;
    private static final double TURN_SPEED = 4.0;
    private static final double GIVE_UP_BLOCKED = 1.0; // Temps contre un mur avant de changer de direction

    final int id;
    final Type type;
    final Player body = new Player();
    final Player.Controls controls = new Player.Controls();
    float yaw;
    final float sunriseLimit; // disparaît quand la lumière du jour dépasse cette valeur

    // Dernier état envoyé aux clients
    final Vector3d sentPosition = new Vector3d();
    float sentYaw;

    private float targetYaw;
    private boolean walking;
    private double stateTime;
    private double blockedTime;

    Mob(int id, Type type, double x, double y, double z, float yaw, float sunriseLimit) {
        this.id = id;
        this.type = type;
        this.yaw = yaw;
        this.sunriseLimit = sunriseLimit;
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

        double turn = wrapAngle(targetYaw - yaw);
        double maxTurn = TURN_SPEED * dt;
        yaw = (float) wrapAngle(yaw + Math.max(-maxTurn, Math.min(maxTurn, turn)));

        controls.yaw = yaw;
        controls.forward = walking ? WALK : 0;
        // Saute par-dessus une marche d'un bloc, et nage pour ne pas couler.
        controls.jump = body.isSwimming() || (walking && body.isOnGround() && body.isBlockedSideways());
    }

    static double wrapAngle(double angle) {
        return angle - 2 * Math.PI * Math.floor((angle + Math.PI) / (2 * Math.PI));
    }
}
