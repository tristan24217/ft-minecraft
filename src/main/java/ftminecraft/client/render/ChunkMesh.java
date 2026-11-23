package ftminecraft.client.render;

import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/** Maillage d'un chunk sur le GPU : un VBO d'entiers, sans indices. */
public final class ChunkMesh {

    public final int cx;
    public final int cz;
    /** Hauteur du plus haut bloc */
    public final int maxY;

    private final int vao;
    private final int vbo;
    private final int vertexCount;
    private final int opaqueCount;
    private final int cubeCount;

    float sortDistance;

    public ChunkMesh(int cx, int cz, int maxY, int[] vertices, int vertexCount, int opaqueCount, int cubeCount) {
        this.cx = cx;
        this.cz = cz;
        this.maxY = maxY;
        this.vertexCount = vertexCount;
        this.opaqueCount = opaqueCount;
        this.cubeCount = cubeCount;

        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);

        IntBuffer data = MemoryUtil.memAllocInt(Math.max(1, vertexCount));
        try {
            data.put(vertices, 0, vertexCount).flip();
            glBufferData(GL_ARRAY_BUFFER, data, GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(data);
        }

        glEnableVertexAttribArray(0);
        glVertexAttribIPointer(0, 1, GL_INT, Integer.BYTES, 0L);
        glBindVertexArray(0);
    }

    public int triangleCount() { return vertexCount / 3; }
    public int cubeCount() { return cubeCount; }
    public boolean hasWater() { return vertexCount > opaqueCount; }

    public void drawOpaque() {
        if (opaqueCount > 0) {
            glBindVertexArray(vao);
            glDrawArrays(GL_TRIANGLES, 0, opaqueCount);
        }
    }

    public void drawWater() {
        if (hasWater()) {
            glBindVertexArray(vao);
            glDrawArrays(GL_TRIANGLES, opaqueCount, vertexCount - opaqueCount);
        }
    }

    public void delete() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
    }
}
