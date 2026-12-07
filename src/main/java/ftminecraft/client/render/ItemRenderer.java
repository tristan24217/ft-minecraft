package ftminecraft.client.render;

import ftminecraft.client.Camera;
import ftminecraft.engine.ShaderProgram;
import ftminecraft.entity.DroppedItem;
import ftminecraft.world.Block;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Dessine les objets tombés au sol : des blocs miniatures qui tournent sur eux-mêmes en flottant un
 * peu au-dessus du sol.
 */
public final class ItemRenderer {

    private static final float DRAW_DISTANCE = 64f;
    private static final float CUBE_SCALE = (float) DroppedItem.SIZE;
    private static final float PLANT_SCALE = 0.4f;
    private static final float HOVER = 0.1f;        // hauteur de flottement au-dessus du sol
    private static final float BOB = 0.05f;
    private static final float STACK_SPREAD = 0.6f;
    private static final float STACK_SPREAD_VERTICAL = 0.3f;
    private static final float STACK_RAISE = 0.1f;
    private static final float SPIN_SPEED = 1.6f;

    private static final int FLOATS_PER_VERTEX = 7;

    private static final int[][] CORNERS = {
            {1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1}, // +X
            {0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0}, // -X
            {0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0}, // +Y
            {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, // -Y
            {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}, // +Z
            {1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0}, // -Z
            {0, 0, 0, 1, 0, 1, 1, 1, 1, 0, 1, 0}, // plante : une diagonale
            {1, 0, 0, 0, 0, 1, 0, 1, 1, 1, 1, 0}, // plante : l'autre
    };
    private static final float[] FACE_LIGHT = {0.80f, 0.80f, 1.00f, 0.50f, 0.65f, 0.65f, 0.92f, 0.92f};
    private static final float[][] UVS = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
    private static final int[] TRIANGLE_CORNERS = {0, 1, 2, 0, 2, 3};
    private static final int[] BACK_TRIANGLE_CORNERS = {0, 2, 1, 0, 3, 2};

    private final ShaderProgram shader = new ShaderProgram("/shaders/item.vert", "/shaders/item.frag");
    private final int vao;
    private final int vbo;
    private final int[] firstVertex = new int[Block.count()];
    private final int[] vertexCount = new int[Block.count()];
    private final Matrix4f transform = new Matrix4f();

    public ItemRenderer() {
        FloatBuffer data = MemoryUtil.memAllocFloat(Block.count() * 36 * FLOATS_PER_VERTEX);
        try {
            int vertex = 0;
            for (int id = 0; id < Block.count(); id++) {
                Block block = Block.byId(id);
                firstVertex[id] = vertex;
                if (block == Block.AIR) {
                    continue;
                }
                if (block.plant) {
                    for (int face = 6; face < 8; face++) {
                        putQuad(data, face, block.texture(0).ordinal(), TRIANGLE_CORNERS);
                        putQuad(data, face, block.texture(0).ordinal(), BACK_TRIANGLE_CORNERS);
                    }
                    vertex += 24;
                } else {
                    for (int face = 0; face < 6; face++) {
                        putQuad(data, face, block.texture(face).ordinal(), TRIANGLE_CORNERS);
                    }
                    vertex += 36;
                }
                vertexCount[id] = vertex - firstVertex[id];
            }
            data.flip();

            vao = glGenVertexArrays();
            vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, data, GL_STATIC_DRAW);
            int stride = FLOATS_PER_VERTEX * Float.BYTES;
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0L);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 3L * Float.BYTES);
            glEnableVertexAttribArray(2);
            glVertexAttribPointer(2, 1, GL_FLOAT, false, stride, 6L * Float.BYTES);
            glBindVertexArray(0);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    private static void putQuad(FloatBuffer data, int face, int layer, int[] triangleCorners) {
        for (int corner : triangleCorners) {
            data.put(CORNERS[face][corner * 3] - 0.5f)
                    .put(CORNERS[face][corner * 3 + 1] - 0.5f)
                    .put(CORNERS[face][corner * 3 + 2] - 0.5f)
                    .put(UVS[corner][0]).put(UVS[corner][1]).put(layer)
                    .put(FACE_LIGHT[face]);
        }
    }

    /** Dessine les objets proches. */
    public void render(Camera camera, float aspect, List<DroppedItem> items, float brightness) {
        if (items.isEmpty()) {
            return;
        }
        Matrix4f viewProjection = camera.viewProjection(aspect);
        shader.bind();
        shader.setFloat("uBrightness", brightness);
        glBindVertexArray(vao);

        for (DroppedItem item : items) {
            float x = (float) (item.position.x - camera.position.x);
            float y = (float) (item.position.y - camera.position.y);
            float z = (float) (item.position.z - camera.position.z);
            if (x * x + y * y + z * z > DRAW_DISTANCE * DRAW_DISTANCE) {
                continue;
            }
            float age = (float) item.age();
            float scale = item.block.plant ? PLANT_SCALE : CUBE_SCALE;
            float lift = scale * 0.5f + HOVER + BOB * (float) Math.sin(age * 2.5f);

            int id = item.block.ordinal();
            int copies = item.count >= 49 ? 5 : item.count >= 33 ? 4 : item.count >= 17 ? 3 : item.count >= 2 ? 2 : 1;
            for (int i = 0; i < copies; i++) {
                float dx = i == 0 ? 0 : jitter(item.id, i, 0) * STACK_SPREAD;
                float dy = i == 0 ? 0 : STACK_RAISE + jitter(item.id, i, 1) * STACK_SPREAD_VERTICAL;
                float dz = i == 0 ? 0 : jitter(item.id, i, 2) * STACK_SPREAD;
                transform.set(viewProjection)
                        .translate(x, y + lift, z)
                        .rotateY(age * SPIN_SPEED)
                        .scale(scale)
                        .translate(dx, dy, dz);
                shader.setMat4("uTransform", transform);
                glDrawArrays(GL_TRIANGLES, firstVertex[id], vertexCount[id]);
            }
        }
        glBindVertexArray(0);
    }

    public void renderIcon(Block block, float centerX, float centerY, float size, int screenWidth, int screenHeight) {
        transform.setOrtho(0, screenWidth, screenHeight, 0, -1000, 1000)
                .translate(centerX, centerY, 0);
        if (block.plant) {
            float narrow = size / (float) Math.sqrt(2);
            transform.scale(narrow, -size, narrow);
        } else {
            transform.scale(size, -size, size)
                    .rotateX((float) Math.toRadians(30));
        }
        transform.rotateY((float) Math.toRadians(45));
        shader.bind();
        shader.setMat4("uTransform", transform);
        shader.setFloat("uBrightness", 1f);
        glBindVertexArray(vao);
        int id = block.ordinal();
        glDrawArrays(GL_TRIANGLES, firstVertex[id], vertexCount[id]);
        glBindVertexArray(0);
    }

    /**
     * Rendu du bloc tenu à la première personne.
     */
    public void renderHeld(Matrix4f transform, Block block, float brightness) {
        shader.bind();
        shader.setMat4("uTransform", transform);
        shader.setFloat("uBrightness", brightness);
        glBindVertexArray(vao);
        int id = block.ordinal();
        glDrawArrays(GL_TRIANGLES, firstVertex[id], vertexCount[id]);
        glBindVertexArray(0);
    }

    private static float jitter(int id, int copy, int axis) {
        int h = id * 0x9E3779B1 + copy * 0x85EBCA77 + axis * 0xC2B2AE3D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return (h & 0xFFFF) / 32767.5f - 1f;
    }

    public void delete() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        shader.delete();
    }
}
