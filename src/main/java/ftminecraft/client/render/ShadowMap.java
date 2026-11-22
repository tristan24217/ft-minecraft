package ftminecraft.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_TEXTURE_WRAP_R;
import static org.lwjgl.opengl.GL13.GL_CLAMP_TO_BORDER;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Carte d'ombres du soleil
 */
public final class ShadowMap {
    
    public static final int SIZE = 4096;
    public static final float RADIUS = 96f;
    public static final float SUNWARD = 256f;
    public static final float BEYOND = 128f;
    // Avancement de l'ombre à chaque seconde
    private static final float STEP_COS = (float) Math.cos(Math.toRadians(1.0));

    private final int texture;
    private final int framebuffer;

    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f().setOrtho(-RADIUS, RADIUS, -RADIUS, RADIUS, 0, SUNWARD + BEYOND);
    private final Matrix4f lightViewProjection = new Matrix4f();
    private final Matrix4f shadowMatrix = new Matrix4f();
    private final Vector3f center = new Vector3f();
    private final Vector3f eye = new Vector3f();
    private final Vector3f up = new Vector3f();
    private final Vector3f direction = new Vector3f(); // direction du soleil utilisée par la carte

    public ShadowMap() {
        texture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, SIZE, SIZE, 0, GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        // Comparaison faite par le GPU (sampler2DShadow), avec filtrage : il renvoie directement la part
        // éclairée, adoucie entre 4 texels voisins.
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);
        // Hors de la carte : profondeur maximale, donc éclairé.
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_BORDER);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_BORDER);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_BORDER);
        glTexParameterfv(GL_TEXTURE_2D, GL_TEXTURE_BORDER_COLOR, new float[]{1, 1, 1, 1});
        glBindTexture(GL_TEXTURE_2D, 0);

        framebuffer = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, texture, 0);
        glDrawBuffer(GL_NONE);
        glReadBuffer(GL_NONE);
        int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        if (status != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Framebuffer des ombres incomplet : 0x" + Integer.toHexString(status));
        }
    }

    /**
     * Place la carte autour de la caméra pour une lumière venant de lightDirection.
     */
    public void update(Vector3d cameraPosition, Vector3fc lightDirection) {
        if (direction.dot(lightDirection) < STEP_COS) {
            direction.set(lightDirection);
        }
        if (Math.abs(direction.y) > 0.99f) {
            up.set(0, 0, 1);
        } else {
            up.set(0, 1, 0);
        }
        view.setLookAt(direction.x, direction.y, direction.z, 0, 0, 0, up.x, up.y, up.z);
        double texel = 2.0 * RADIUS / SIZE;
        double rightX = view.m00(), rightY = view.m10(), rightZ = view.m20();
        double upX = view.m01(), upY = view.m11(), upZ = view.m21();
        // Position absolue de la caméra le long de ces axes
        double alongRight = cameraPosition.x * rightX + cameraPosition.y * rightY + cameraPosition.z * rightZ;
        double alongUp = cameraPosition.x * upX + cameraPosition.y * upY + cameraPosition.z * upZ;
        double shiftRight = Math.floor(alongRight / texel) * texel - alongRight;
        double shiftUp = Math.floor(alongUp / texel) * texel - alongUp;
        center.set((float) (rightX * shiftRight + upX * shiftUp),
                (float) (rightY * shiftRight + upY * shiftUp),
                (float) (rightZ * shiftRight + upZ * shiftUp));

        direction.mul(SUNWARD, eye).add(center);
        view.setLookAt(eye.x, eye.y, eye.z, center.x, center.y, center.z, up.x, up.y, up.z);
        projection.mul(view, lightViewProjection);
        shadowMatrix.translation(0.5f, 0.5f, 0.5f).scale(0.5f).mul(lightViewProjection);
    }

    /** Commence le rendu de la carte */
    public void begin() {
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glViewport(0, 0, SIZE, SIZE);
        glClear(GL_DEPTH_BUFFER_BIT);
    }

    public void end() {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    public void bindTexture(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glActiveTexture(GL_TEXTURE0);
    }

    /** Monde vers l'espace de projection du soleil. */
    public Matrix4f lightViewProjection() { return lightViewProjection; }
    /** Monde vers les coordonnées de texture et la profondeur de la carte. */
    public Matrix4f shadowMatrix() { return shadowMatrix; }

    public void delete() {
        glDeleteFramebuffers(framebuffer);
        glDeleteTextures(texture);
    }
}
