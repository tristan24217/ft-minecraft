package ftminecraft.engine;

import java.util.Arrays;

public final class MeshBuilder {

    public static final int FLOATS_PER_VERTEX = 9;

    private float[] vertices = new float[4096];
    private int[] indices = new int[2048];
    private int vertexFloats;
    private int indexCount;

    public void quad(float x0, float y0, float z0,
                     float x1, float y1, float z1,
                     float x2, float y2, float z2,
                     float x3, float y3, float z3,
                     float nx, float ny, float nz,
                     float r, float g, float b) {
        int base = vertexFloats / FLOATS_PER_VERTEX;
        vertex(x0, y0, z0, nx, ny, nz, r, g, b);
        vertex(x1, y1, z1, nx, ny, nz, r, g, b);
        vertex(x2, y2, z2, nx, ny, nz, r, g, b);
        vertex(x3, y3, z3, nx, ny, nz, r, g, b);

        if (indexCount + 6 > indices.length) {
            indices = Arrays.copyOf(indices, indices.length * 2);
        }
        indices[indexCount++] = base;
        indices[indexCount++] = base + 1;
        indices[indexCount++] = base + 2;
        indices[indexCount++] = base;
        indices[indexCount++] = base + 2;
        indices[indexCount++] = base + 3;
    }

    private void vertex(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b) {
        if (vertexFloats + FLOATS_PER_VERTEX > vertices.length) {
            vertices = Arrays.copyOf(vertices, vertices.length * 2);
        }
        vertices[vertexFloats++] = x;
        vertices[vertexFloats++] = y;
        vertices[vertexFloats++] = z;
        vertices[vertexFloats++] = nx;
        vertices[vertexFloats++] = ny;
        vertices[vertexFloats++] = nz;
        vertices[vertexFloats++] = r;
        vertices[vertexFloats++] = g;
        vertices[vertexFloats++] = b;
    }

    public float[] vertices() { return vertices; }
    public int vertexFloatCount() { return vertexFloats; }
    public int[] indices() { return indices; }
    public int indexCount() { return indexCount; }
    public int triangleCount() { return indexCount / 3; }

    /** Envoie la géométrie au GPU. À appeler sur le thread qui possède le contexte OpenGL. */
    public Mesh build() {
        return new Mesh(this);
    }
}
