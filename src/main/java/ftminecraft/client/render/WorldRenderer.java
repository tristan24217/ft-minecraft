package ftminecraft.client.render;

import ftminecraft.client.Camera;
import ftminecraft.engine.ShaderProgram;
import ftminecraft.world.Chunk;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** Possède les maillages des chunks sur le GPU et les dessine. */
public final class WorldRenderer {

    private static final float CHUNK_HALF_DIAGONAL = Chunk.SIZE * 0.7072f;

    private final ShaderProgram shader = new ShaderProgram("/shaders/chunk.vert", "/shaders/chunk.frag");
    private final BlockTextureArray textures = new BlockTextureArray();
    private final Map<Long, ChunkMesh> meshes = new HashMap<>();
    private final Frustum frustum = new Frustum();

    private int drawnChunks;
    private long drawnTriangles;

    /** Installe le maillage d'un chunk. */
    public void setMesh(Chunk chunk, int[] vertices, int vertexCount) {
        removeMesh(chunk.key());
        if (vertexCount > 0) {
            meshes.put(chunk.key(), new ChunkMesh(chunk.cx, chunk.cz, chunk.topY(), vertices, vertexCount));
        }
    }

    public void removeMesh(long key) {
        ChunkMesh mesh = meshes.remove(key);
        if (mesh != null) {
            mesh.delete();
        }
    }

    /**
     * Dessine les chunks situés à moins de renderDistance blocs et dans le champ de la caméra.
     */
    public void render(Camera camera, float aspect, Vector3f fogColor, float renderDistance) {
        Matrix4f viewProjection = camera.viewProjection(aspect);
        frustum.set(viewProjection);

        shader.bind();
        shader.setMat4("uViewProjection", viewProjection);
        shader.setVec3("uFogColor", fogColor);
        shader.setFloat("uFogStart", renderDistance * 0.65f);
        shader.setFloat("uFogEnd", renderDistance);
        textures.bind(0);

        drawnChunks = 0;
        drawnTriangles = 0;
        float maxDistance = renderDistance + CHUNK_HALF_DIAGONAL;
        float maxDistanceSquared = maxDistance * maxDistance;

        for (ChunkMesh mesh : meshes.values()) {
            float x = (float) ((double) mesh.cx * Chunk.SIZE - camera.position.x);
            float y = (float) -camera.position.y;
            float z = (float) ((double) mesh.cz * Chunk.SIZE - camera.position.z);

            float centerX = x + Chunk.SIZE * 0.5f;
            float centerZ = z + Chunk.SIZE * 0.5f;
            if (centerX * centerX + centerZ * centerZ > maxDistanceSquared) {
                continue; // trop loin
            }
            if (!frustum.intersectsBox(x, y, z, x + Chunk.SIZE, y + mesh.maxY + 1, z + Chunk.SIZE)) {
                continue; // hors champ
            }

            shader.setVec3("uChunkOffset", x, y, z);
            mesh.draw();
            drawnChunks++;
            drawnTriangles += mesh.triangleCount();
        }
    }

    public int meshCount() { return meshes.size(); }
    /** Chunks réellement dessinés à la dernière image, après culling. */
    public int drawnChunks() { return drawnChunks; }
    public long drawnTriangles() { return drawnTriangles; }

    public void delete() {
        for (ChunkMesh mesh : meshes.values()) {
            mesh.delete();
        }
        meshes.clear();
        textures.delete();
        shader.delete();
    }

    /** Lie le tableau de textures des blocs, pour les autres rendus. */
    public void bindTextures(int unit) {
        textures.bind(unit);
    }
}
