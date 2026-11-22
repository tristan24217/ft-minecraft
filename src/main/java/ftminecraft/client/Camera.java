package ftminecraft.client;

import org.joml.Matrix4f;
import org.joml.Vector3d;

/**
 * Caméra à la première personne.
 */
public final class Camera {

    private static final float MAX_PITCH = (float) Math.toRadians(89.9);

    public final Vector3d position = new Vector3d();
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

    public float yaw() { return yaw; }
    public float pitch() { return pitch; }

    public Matrix4f viewProjection(float aspect) {
        projection.setPerspective((float) Math.toRadians(fovDegrees), aspect, near, far);
        view.identity().rotateX(-pitch).rotateY(yaw);
        return projection.mul(view, viewProjection);
    }

    public float yawDegrees() { return (float) Math.toDegrees(yaw); }
    public float pitchDegrees() { return (float) Math.toDegrees(pitch); }
    public float far() { return far; }

    public void setFov(float degrees) {
        fovDegrees = degrees;
    }

    public Matrix4f projection(float aspect) {
        return projection.setPerspective((float) Math.toRadians(fovDegrees), aspect, near, far);
    }

    /** Direction du regard. */
    public Vector3d direction(Vector3d out) {
        double cosPitch = Math.cos(pitch);
        return out.set(Math.sin(yaw) * cosPitch, Math.sin(pitch), -Math.cos(yaw) * cosPitch);
    }
}
