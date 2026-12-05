package ftminecraft.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryStack;

import ftminecraft.client.Camera;
import ftminecraft.client.RemotePlayer;
import ftminecraft.engine.ShaderProgram;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

import java.nio.FloatBuffer;
import java.util.Collection;

public final class PlayerRenderer {
    
    private static final float PIXEL = 1.8f / 32f;
    private static final float ARMS_FORWARD = (float) (Math.PI / 2);
    private static final Vector3f SKIN = new Vector3f(0.85f, 0.66f, 0.50f);
    private static final Vector3f EYES = new Vector3f(0.12f, 0.12f, 0.18f);
    private static final Vector3f TROUSERS = new Vector3f(0.22f, 0.24f, 0.40f);
    private static final Vector3f SHOES = new Vector3f(0.20f, 0.15f, 0.12f);
    // Couleur du haut différente pour chaque pseudo et conservée d'une partie à l'autre.
    private static final Vector3f[] SHIRTS = {
            new Vector3f(0.75f, 0.22f, 0.20f), new Vector3f(0.20f, 0.55f, 0.30f), new Vector3f(0.22f, 0.40f, 0.75f),
            new Vector3f(0.85f, 0.65f, 0.15f), new Vector3f(0.55f, 0.30f, 0.65f), new Vector3f(0.15f, 0.60f, 0.65f),
            new Vector3f(0.90f, 0.45f, 0.20f), new Vector3f(0.45f, 0.45f, 0.45f),
    };
    // Zombie : peau verte, chemise turquoise, pantalon violet foncé.
    private static final Vector3f ZOMBIE_SKIN = new Vector3f(0.36f, 0.55f, 0.30f);
    private static final Vector3f ZOMBIE_SHIRT = new Vector3f(0.15f, 0.50f, 0.55f);
    private static final Vector3f ZOMBIE_TROUSERS = new Vector3f(0.27f, 0.22f, 0.50f);
    private static final Vector3f ZOMBIE_EYES = new Vector3f(0.05f, 0.05f, 0.05f);
    private static final int FLAMES = 8;
    private static final Vector3f FLAME_YELLOW = new Vector3f(1.0f, 0.85f, 0.25f);
    private static final Vector3f FLAME_ORANGE = new Vector3f(1.0f, 0.45f, 0.08f);

    private final ShaderProgram shader = new ShaderProgram("/shaders/player.vert", "/shaders/player.frag");
    private final int vao = glGenVertexArrays();
    private final int vbo = glGenBuffers();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Matrix4f body = new Matrix4f();
    private final Matrix4f part = new Matrix4f();
    private final Matrix4f model = new Matrix4f();

    public PlayerRenderer() {
        float[][] faces = {
                {1, 0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1},
                {-1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0},
                {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0},
                {0, -1, 0, 0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1},
                {0, 0, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1},
                {0, 0, -1, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0},
        };
        int[] order = {0, 1, 2, 0, 2, 3};
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer data = stack.mallocFloat(36 * 6);
            for (float[] face : faces) {
                for (int corner : order) {
                    data.put(face[3 + corner * 3]).put(face[4 + corner * 3]).put(face[5 + corner * 3]);
                    data.put(face[0]).put(face[1]).put(face[2]);
                }
            }
            data.flip();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, data, GL_STATIC_DRAW);
        }
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 6 * Float.BYTES, 0L);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 6 * Float.BYTES, 3L * Float.BYTES);
        glBindVertexArray(0);
    }

    public void render(Camera camera, float aspect, Collection<RemotePlayer> players, Collection<RemotePlayer> zombies,
                       Vector3fc lightDirection, Vector3fc lightColor, Vector3fc ambient, Vector3fc fogColor,
                       float fogStart, float fogEnd) {
        if (players.isEmpty() && zombies.isEmpty()) {
            return;
        }
        viewProjection.set(camera.viewProjection(aspect));
        shader.bind();
        shader.setMat4("uViewProjection", viewProjection);
        shader.setVec3("uLightDirection", lightDirection);
        shader.setVec3("uLightColor", lightColor);
        shader.setVec3("uAmbient", ambient);
        shader.setVec3("uFogColor", fogColor);
        shader.setFloat("uFogStart", fogStart);
        shader.setFloat("uFogEnd", fogEnd);
        glBindVertexArray(vao);

        for (RemotePlayer player : players) {
            Vector3f shirt = SHIRTS[Math.floorMod(player.name.hashCode(), SHIRTS.length)];
            character(camera, player, SKIN, EYES, shirt, TROUSERS, SHOES, false);
        }
        for (RemotePlayer zombie : zombies) {
            character(camera, zombie, ZOMBIE_SKIN, ZOMBIE_EYES, ZOMBIE_SHIRT, ZOMBIE_TROUSERS, ZOMBIE_TROUSERS, true);
        }
        
        glBindVertexArray(0);
    }

    /** Dessin du bras de notre joueur à la première personne */
    public void renderArm(Matrix4f projection, Matrix4f model, Vector3fc lightDirection, Vector3fc lightColor,
                          Vector3fc ambient) {
        shader.bind();
        shader.setMat4("uViewProjection", projection);
        shader.setVec3("uLightDirection", lightDirection);
        shader.setVec3("uLightColor", lightColor);
        shader.setVec3("uAmbient", ambient);
        shader.setFloat("uFogStart", 1000);
        shader.setFloat("uFogEnd", 1001);
        shader.setFloat("uHurt", 0);
        shader.setFloat("uBurn", 0);
        shader.setFloat("uEmissive", 0);
        shader.setMat4("uModel", model);
        shader.setVec3("uColor", SKIN);
        glBindVertexArray(vao);
        glDrawArrays(GL_TRIANGLES, 0, 36);
        glBindVertexArray(0);
    }

    /** Dessin d'un personnage du jeu (joueur et zombie). */
    private void character(Camera camera, RemotePlayer who, Vector3f skin, Vector3f eyes, Vector3f shirt,
                           Vector3f trousers, Vector3f shoes, boolean armsForward) {
        // Repère du personnage.
        body.translation((float) (who.position.x - camera.position.x),
                        (float) (who.position.y - camera.position.y),
                        (float) (who.position.z - camera.position.z))
                .rotateY(-who.yaw)
                .rotateZ(who.fallAngle())
                .scale(PIXEL);
        float swing = who.limbSwing();
        float strike = who.armSwing();
        shader.setFloat("uHurt", who.hurtTint());
        shader.setFloat("uBurn", who.burning ? 0.75f + 0.25f * (float) Math.sin(System.nanoTime() / 6e7 + who.id) : 0);
        shader.setFloat("uEmissive", 0);

        // Jambes qui se balancent en sens opposés.
        limb(-4, 12, -2, 4, 12, 4, swing, trousers);
        limb(0, 12, -2, 4, 12, 4, -swing, trousers);
        limb(-4, 12, -2.2f, 4.1f, 2, 4.4f, swing, shoes, true);
        limb(-0.1f, 12, -2.2f, 4.1f, 2, 4.4f, -swing, shoes, true);
        // Corps.
        box(body, -4, 12, -2, 8, 12, 4, shirt);
        // Bras dans la position inverse des jambes, ou tendus vers l'avant qui ballottent un peu.
        float leftArm = armsForward ? ARMS_FORWARD + swing * 0.2f + strike * 0.6f : -swing;
        float rightArm = armsForward ? ARMS_FORWARD - swing * 0.2f + strike * 0.6f : swing + strike * 1.6f;
        limb(-8, 24, -2, 4, 12, 4, leftArm, armsForward ? skin : shirt);
        limb(4, 24, -2, 4, 12, 4, rightArm, armsForward ? skin : shirt);
        // Tête qui suit le regard vers le haut ou le bas, avec deux yeux sur l'avant.
        part.set(body).translate(0, 24, 0).rotateX(who.pitch);
        box(part, -4, 0, -4, 8, 8, 8, skin);
        box(part, -3, 3, -4.15f, 2, 1.5f, 0.2f, eyes);
        box(part, 1, 3, -4.15f, 2, 1.5f, 0.2f, eyes);

        if (who.burning) {
            flames(who);
        }
    }

    /** Quelques flammes qui montent le long du corps et rétrécissent, sans éclairage. */
    private void flames(RemotePlayer who) {
        shader.setFloat("uHurt", 0);
        shader.setFloat("uBurn", 0);
        shader.setFloat("uEmissive", 1);
        double time = System.nanoTime() / 1e9;
        for (int k = 0; k < FLAMES; k++) {
            double phase = (time * 1.6 + k / (double) FLAMES + who.id * 0.37) % 1.0;
            float size = (float) (3.5 * (1 - phase) + 0.8);
            float x = (float) (Math.sin(k * 2.1 + time * 3) * 5) - size / 2;
            float z = (float) (Math.cos(k * 1.7 + time * 2.3) * 3) - size / 2;
            float y = (float) (2 + phase * 30);
            box(body, x, y, z, size, size, size, phase < 0.4 ? FLAME_YELLOW : FLAME_ORANGE);
        }
        shader.setFloat("uEmissive", 0);
    }

    /** Membre qui pend sous son pivot et tourne autour de lui. */
    private void limb(float x, float pivotY, float z, float w, float h, float d, float angle, Vector3f color) {
        limb(x, pivotY, z, w, h, d, angle, color, false);
    }

    private void limb(float x, float pivotY, float z, float w, float h, float d, float angle, Vector3f color,
                      boolean footOnly) {
        part.set(body).translate(0, pivotY, 0).rotateX(angle);
        float top = footOnly ? -12 : -h;
        box(part, x, top, z, w, h, d, color);
    }

    /** Dessin d'un pavé de w x h x d pixels. */
    private void box(Matrix4f frame, float x, float y, float z, float w, float h, float d, Vector3f color) {
        model.set(frame).translate(x, y, z).scale(w, h, d);
        shader.setMat4("uModel", model);
        shader.setVec3("uColor", color);
        glDrawArrays(GL_TRIANGLES, 0, 36);
    }

    public void delete() {
        glDeleteBuffers(vbo);
        glDeleteVertexArrays(vao);
        shader.delete();
    }
}
