package ftminecraft.client;

import org.joml.Vector3d;

public final class RemotePlayer {

    private static final double SMOOTHING = 15; // Rattrapage du serveur de la position
    private static final double TELEPORT_DISTANCE = 8;
    private static final double HURT_TIME = 0.4;
    private static final double STRIDE = 0.9;

    public final int id;
    public final String name;
    public final Vector3d position = new Vector3d();
    public float yaw;
    public float pitch;
    public double hurtTime;
    
    private final Vector3d target = new Vector3d();
     private float targetYaw;
    private float targetPitch;
    private double walked;
    private double swing;

    public RemotePlayer(int id, String name, double x, double y, double z, float yaw, float pitch) {
        this.id = id;
        this.name = name;
        position.set(x, y, z);
        target.set(x, y, z);
        this.yaw = targetYaw = yaw;
        this.pitch = targetPitch = pitch;
    }

    public void moveTo(double x, double y, double z, float newYaw, float newPitch) {
        target.set(x, y, z);
        targetYaw = newYaw;
        targetPitch = newPitch;
    }

    /** Si le joueur est frappé, il rougit pendant quelques secondes. */
    public void hurt() {
        hurtTime = HURT_TIME;
    }

    public float hurtTint() {
        return (float) Math.max(0, hurtTime / HURT_TIME);
    }

    public void update(double dt) {
        hurtTime = Math.max(0, hurtTime - dt);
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
