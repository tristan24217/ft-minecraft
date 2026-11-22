package ftminecraft.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

import ftminecraft.client.Camera;
import ftminecraft.client.DayCycle;
import ftminecraft.engine.ShaderProgram;
import ftminecraft.world.gen.Noise;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

import java.nio.FloatBuffer;

public class CloudRenderer {
    
    public static final double ALTITUDE = 192;
    private static final int CELL = 12;
    private static final int THICKNESS = 4;
    private static final int RADIUS_CELLS = 24;
    private static final double WIND_SPEED = 1.2;
    private static final double COVERAGE = 0.08;
    private static final float FADE_START = 160f;
    private static final float FADE_END = 280f;
    private static final float ALPHA = 0.82f;

    private static final int FLOATS_PER_VERTEX = 4;
    // Éclairement fixe des faces
    private static final float TOP = 1.0f, BOTTOM = 0.72f, SIDE_X = 0.88f, SIDE_Z = 0.80f;
    private static final Vector3f SUNSET_TINT = new Vector3f(1.0f, 0.62f, 0.50f); // rose orangé du couchant

    private final ShaderProgram shader = new ShaderProgram("/shaders/cloud.vert", "/shaders/cloud.frag");
    private final Noise noise;
    private final int vao = glGenVertexArrays();
    private final int vbo = glGenBuffers();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Vector3f color = new Vector3f();
    private FloatBuffer data = MemoryUtil.memAllocFloat(1 << 16);
    private int vertexCount;

    private double drift; // distance parcourue par les nuages depuis le lancement
    private boolean built;
    private long builtCenterX, builtCenterZ;

    public CloudRenderer(long seed) {
        noise = new Noise(seed * 31 + 99);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        int stride = FLOATS_PER_VERTEX * Float.BYTES;
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0L);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 1, GL_FLOAT, false, stride, 3L * Float.BYTES);
        glBindVertexArray(0);
    }

    /** Une case de nuage est pleine ? */
    private boolean filled(long cellX, long cellZ) {
        double value = noise.fbm(cellX / 9.0, cellZ / 9.0, 3) + 0.25 * noise.sample(cellX / 2.3 + 100, cellZ / 2.3);
        return value > COVERAGE;
    }

    /** Fait avancer le vent */
    public void update(Vector3d cameraPostion, double dt) {
        drift += WIND_SPEED * dt;
        long centerX = (long) Math.floor((cameraPostion.x - drift) / CELL);
        long centerZ = (long) Math.floor(cameraPostion.z / CELL);
        if (!built || centerX != builtCenterX || centerZ != builtCenterZ) {
            build(centerX, centerZ);
        }
    }

    private void build(long centerX, long centerZ) {
        built = true;
        builtCenterX = centerX;
        builtCenterZ = centerZ;
        int size = 2 * RADIUS_CELLS + 1;
        // On calcule une case de plus de chaque côté, pour savoir si les cases du bord ont un voisin.
        boolean[] cells = new boolean[(size + 2) * (size + 2)];
        for (int z = 0; z < size + 2; z++) {
            for (int x = 0; x < size + 2; x++) {
                cells[z * (size + 2) + x] = filled(centerX - RADIUS_CELLS - 1 + x, centerZ - RADIUS_CELLS - 1 + z);
            }
        }

        data.clear();
        vertexCount = 0;
        for (int z = 1; z <= size; z++) {
            for (int x = 1; x <= size; x++) {
                if (!cells[z * (size + 2) + x]) {
                    continue;
                }
                float x0 = (x - 1) * CELL, x1 = x0 + CELL;
                float z0 = (z - 1) * CELL, z1 = z0 + CELL;
                float y0 = 0, y1 = THICKNESS;
                quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, TOP);
                quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, BOTTOM);
                if (!cells[z * (size + 2) + x + 1]) quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, SIDE_X);
                if (!cells[z * (size + 2) + x - 1]) quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, SIDE_X);
                if (!cells[(z + 1) * (size + 2) + x]) quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, SIDE_Z);
                if (!cells[(z - 1) * (size + 2) + x]) quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, SIDE_Z);
            }
        }
        data.flip();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, data, GL_DYNAMIC_DRAW);
    }

    /** Un quadrilatère, coins dans le sens anti-horaire vu de l'extérieur, en deux triangles. */
    private void quad(float ax, float ay, float az, float bx, float by, float bz,
                      float cx, float cy, float cz, float dx, float dy, float dz, float shade) {
        if (data.remaining() < 6 * FLOATS_PER_VERTEX) {
            FloatBuffer bigger = MemoryUtil.memAllocFloat(data.capacity() * 2);
            data.flip();
            bigger.put(data);
            MemoryUtil.memFree(data);
            data = bigger;
        }
        data.put(ax).put(ay).put(az).put(shade).put(bx).put(by).put(bz).put(shade).put(cx).put(cy).put(cz).put(shade);
        data.put(ax).put(ay).put(az).put(shade).put(cx).put(cy).put(cz).put(shade).put(dx).put(dy).put(dz).put(shade);
        vertexCount += 6;
    }

    /**
     * Dessine les nuages.
     */
    public void render(Camera camera, float aspect, DayCycle day, Vector3fc fogColor) {
        if (vertexCount == 0) {
            return;
        }
        viewProjection.set(camera.viewProjection(aspect));
        double originX = (builtCenterX - RADIUS_CELLS) * (double) CELL + drift;
        double originZ = (builtCenterZ - RADIUS_CELLS) * (double) CELL;
        shader.bind();
        shader.setMat4("uViewProjection", viewProjection);
        shader.setVec3("uOffset", (float) (originX - camera.position.x), (float) (ALTITUDE - camera.position.y),
                (float) (originZ - camera.position.z));
        day.ambient().mul(1.3f, color).add(day.lightColor().x() * 0.9f, day.lightColor().y() * 0.9f,
                day.lightColor().z() * 0.9f);
        color.lerp(SUNSET_TINT, day.sunset() * 0.55f);
        color.set(Math.min(1f, color.x), Math.min(1f, color.y), Math.min(1f, color.z));
        shader.setVec3("uColor", color);
        shader.setVec3("uFogColor", fogColor);
        shader.setFloat("uFadeStart", FADE_START);
        shader.setFloat("uFadeEnd", FADE_END);
        shader.setFloat("uAlpha", ALPHA);
        glBindVertexArray(vao);

        glDisable(GL_CULL_FACE);
        glColorMask(false, false, false, false);
        glDrawArrays(GL_TRIANGLES, 0, vertexCount);
        glColorMask(true, true, true, true);
        glDepthFunc(GL_LEQUAL);
        glDepthMask(false);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDrawArrays(GL_TRIANGLES, 0, vertexCount);
        glDisable(GL_BLEND);
        glDepthMask(true);
        glDepthFunc(GL_LESS);
        glEnable(GL_CULL_FACE);
        glBindVertexArray(0);
    }

    public void delete() {
        glDeleteBuffers(vbo);
        glDeleteVertexArrays(vao);
        MemoryUtil.memFree(data);
        shader.delete();
    }
}
