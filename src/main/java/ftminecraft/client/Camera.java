package ftminecraft.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Caméra à la première personne. */
public final class Camera {

    private static final float MAX_PITCH = (float) Math.toRadians(89.9);

    public final Vector3f position = new Vector3f();
    private float yaw;
    private float pitch;

    private float fovDegrees = 70f;
    private float near = 0.1f;
    private float far = 1000f;

    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f viewProjection = new Matrix4f();

    public void rotate(float deltaYaw, float deltaPitch) {
        yaw = (yaw + deltaYaw) % ((float) (2 * Math.PI));
        pitch = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, pitch + deltaPitch));
    }

    /** Déplacement relatif à l'orientation horizontale de la caméra (avant/droite), plus la verticale. */
    public void move(float forward, float right, float up) {
        float sin = (float) Math.sin(yaw);
        float cos = (float) Math.cos(yaw);
        position.x += forward * sin + right * cos;
        position.z += -forward * cos + right * sin;
        position.y += up;
    }

    public Matrix4f viewProjection(float aspect) {
        projection.setPerspective((float) Math.toRadians(fovDegrees), aspect, near, far);
        view.identity().rotateX(-pitch).rotateY(yaw).translate(-position.x, -position.y, -position.z);
        return projection.mul(view, viewProjection);
    }

    public float yawDegrees() { return (float) Math.toDegrees(yaw); }
    public float pitchDegrees() { return (float) Math.toDegrees(pitch); }
    public float far() { return far; }
}
