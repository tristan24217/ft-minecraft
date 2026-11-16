package ftminecraft.client.render;

import ftminecraft.client.Camera;
import ftminecraft.engine.ShaderProgram;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/** Dessin du contour du bloc visé et le viseur au centre de l'écran par dessus le monde. */
public final class OverlayRenderer {

    private static final float CROSSHAIR_LENGTH = 11f;
    private static final float CROSSHAIR_THICKNESS = 1f;

    private final ShaderProgram shader = new ShaderProgram("/shaders/overlay.vert", "/shaders/overlay.frag");
    private final int outlineVao;
    private final int outlineVbo;
    private final int crosshairVao;
    private final int crosshairVbo;
    private final Matrix4f transform = new Matrix4f();

    public OverlayRenderer() {
        // Les 12 arêtes du cube unité.
        float[] edges = {
                0, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 0,
                0, 1, 0, 1, 1, 0, 1, 1, 0, 1, 1, 1, 1, 1, 1, 0, 1, 1, 0, 1, 1, 0, 1, 0,
                0, 0, 0, 0, 1, 0, 1, 0, 0, 1, 1, 0, 1, 0, 1, 1, 1, 1, 0, 0, 1, 0, 1, 1,
        };
        outlineVao = glGenVertexArrays();
        outlineVbo = glGenBuffers();
        upload(outlineVao, outlineVbo, edges);

        // Dessin du crosshair (croix).
        float l = CROSSHAIR_LENGTH;
        float t = CROSSHAIR_THICKNESS;
        float[] cross = {
                -l, -t, 0, l, -t, 0, l, t, 0, -l, -t, 0, l, t, 0, -l, t, 0,
                -t, -l, 0, t, -l, 0, t, l, 0, -t, -l, 0, t, l, 0, -t, l, 0,
        };
        crosshairVao = glGenVertexArrays();
        crosshairVbo = glGenBuffers();
        upload(crosshairVao, crosshairVbo, cross);
    }

    private static void upload(int vao, int vbo, float[] vertices) {
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            glBufferData(GL_ARRAY_BUFFER, stack.floats(vertices), GL_STATIC_DRAW);
        }
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 3 * Float.BYTES, 0L);
        glBindVertexArray(0);
    }

    /** Contour noir autour du bloc (x, y, z). */
    public void drawBlockOutline(Camera camera, float aspect, int x, int y, int z) {
        // Contour est légèrement plus grand que le bloc pour se voir.
        float grow = 0.003f;
        transform.set(camera.viewProjection(aspect))
                .translate((float) (x - camera.position.x) - grow,
                        (float) (y - camera.position.y) - grow,
                        (float) (z - camera.position.z) - grow)
                .scale(1 + 2 * grow);
        shader.bind();
        shader.setMat4("uTransform", transform);
        shader.setVec4("uColor", 0f, 0f, 0f, 1f);
        glBindVertexArray(outlineVao);
        glDrawArrays(GL_LINES, 0, 24);
    }

    /** Viseur au centre de l'écran. Inversion de la couleur de ce qu'il recouvre pour rester visible. */
    public void drawCrosshair(int screenWidth, int screenHeight) {
        transform.identity().scale(2f / screenWidth, 2f / screenHeight, 1f);
        shader.bind();
        shader.setMat4("uTransform", transform);
        shader.setVec4("uColor", 1f, 1f, 1f, 1f);

        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE_MINUS_DST_COLOR, GL_ZERO);
        glBindVertexArray(crosshairVao);
        glDrawArrays(GL_TRIANGLES, 0, 12);
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
    }

    public void delete() {
        glDeleteVertexArrays(outlineVao);
        glDeleteBuffers(outlineVbo);
        glDeleteVertexArrays(crosshairVao);
        glDeleteBuffers(crosshairVbo);
        shader.delete();
    }
}
