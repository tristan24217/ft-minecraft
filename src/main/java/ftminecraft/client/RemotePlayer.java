package ftminecraft.client;

import org.joml.Vector3d;

public final class RemotePlayer {

    private static final double SMOOTHING = 15; // Rattrapage du serveur de la position
    private static final double TELEPORT_DISTANCE = 8;
    private static final double HURT_TIME = 0.4;
    private static final double SWING_TIME = 0.3; // durée d'un coup de bras
    private static final double DEATH_TIME = 1.0;
    private static final double STRIDE = 0.9;

    public final int id;
    public final String name;
    public final Vector3d position = new Vector3d();
    public float yaw;
    public float pitch;
    public boolean burning;
    public double stepMark;
    public double growlTimer;
    public double splashQuiet;
    
    private final Vector3d target = new Vector3d();
     private float targetYaw;
    private float targetPitch;
    private double walked;
    private double swing;
    private double hurtTime;
    private double swingTime;
    private double deathTime = -1;

    public RemotePlayer(int id, String name, double x, double y, double z, float yaw, float pitch) {
        this.id = id;
        this.name = name;
        position.set(x, y, z);
        target.set(x, y, z);
        this.yaw = targetYaw = yaw;
        this.pitch = targetPitch = pitch;
    }

    public void moveTo(double x, double y, double z, float newYaw, float newPitch) {
        if (isDying()) {
            return;
        }
        target.set(x, y, z);
        targetYaw = newYaw;
        targetPitch = newPitch;
    }

    /** Si le joueur est frappé, il rougit pendant quelques secondes. */
    public void hurt() {
        hurtTime = HURT_TIME;
    }

    /** Donne un coup de bras. */
    public void swingArm() {
        swingTime = SWING_TIME;
    }

    public void die() {
        if (!isDying()) {
            deathTime = 0;
            hurtTime = HURT_TIME;
        }
    }

    /** Distance parcourue depuis son apparition. */
    public double walked() {
        return walked;
    }

    public boolean isDying() {
        return deathTime >= 0;
    }

    public boolean isDeathOver() {
        return deathTime >= DEATH_TIME;
    }

    /** Intensité du rouge */
    public float hurtTint() {
        return isDying() ? 1 : (float) Math.max(0, hurtTime / HURT_TIME);
    }

     /** Avancement du coup de bras. */
    public float armSwing() {
        return swingTime <= 0 ? 0 : (float) Math.sin((1 - swingTime / SWING_TIME) * Math.PI);
    }

    /** Angle de la chute. */
    public float fallAngle() {
        if (!isDying()) {
            return 0;
        }
        double t = Math.min(1, deathTime / (DEATH_TIME * 0.6)); 
        return (float) (Math.sin(t * Math.PI / 2) * Math.PI / 2);
    }

    public void update(double dt) {
        hurtTime = Math.max(0, hurtTime - dt);
        swingTime = Math.max(0, swingTime - dt);
        if (isDying()) {
            deathTime += dt;
            swing += (0 - swing) * Math.min(1, dt * 10); // les jambes s'arrêtent
            return;
        }
        double distance = position.distance(target);
        if (distance > TELEPORT_DISTANCE) {
            position.set(target);
        } else {
            double t = 1 - Math.exp(-SMOOTHING * dt);
            double beforeX = position.x, beforeZ = position.z;
            position.lerp(target, t);
            double horizontal = Math.hypot(position.x - beforeX, position.z - beforeZ);
            walked += horizontal;
            double speed = dt > 0 ? horizontal / dt : 0;
            double wanted = Math.min(1, speed / 3.0);
            swing += (wanted - swing) * Math.min(1, dt * 10);
        }
        float t = (float) (1 - Math.exp(-SMOOTHING * dt));
        yaw += wrapAngle(targetYaw - yaw) * t;
        pitch += (targetPitch - pitch) * t;
    }

    /** Angle de balancement des jambes. */
    public float limbSwing() {
        return (float) (Math.sin(walked / STRIDE * Math.PI) * 0.75 * swing);
    }

    private static float wrapAngle(float angle) {
        double twoPi = 2 * Math.PI;
        double wrapped = angle - twoPi * Math.floor((angle + Math.PI) / twoPi);
        return (float) wrapped;
    }
}
