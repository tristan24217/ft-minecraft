package ftminecraft.client.render;

import ftminecraft.client.Camera;
import ftminecraft.engine.ShaderProgram;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Construit et dessine les maillages des chunks. */
public final class WorldRenderer {

    private final ShaderProgram shader = new ShaderProgram("/shaders/chunk.vert", "/shaders/chunk.frag");
    private final BlockTextureArray textures = new BlockTextureArray();
    private final ChunkMesher mesher = new ChunkMesher();
    private final List<ChunkMesh> meshes = new ArrayList<>();

    private long triangleCount;

    /** Maille tous les chunks du monde. */
    public void buildAll(World world) {
        for (ChunkMesh mesh : meshes) {
            mesh.delete();
        }
        meshes.clear();
        triangleCount = 0;

        for (Chunk chunk : world.chunks()) {
            mesher.build(world, chunk);
            if (mesher.vertexCount() == 0) {
                continue;
            }
            ChunkMesh mesh = new ChunkMesh(chunk.cx, chunk.cz, mesher.vertices(), mesher.vertexCount());
            meshes.add(mesh);
            triangleCount += mesh.triangleCount();
        }
    }

    public void render(Camera camera, float aspect, Vector3f fogColor, float fogStart, float fogEnd) {
        shader.bind();
        shader.setMat4("uViewProjection", camera.viewProjection(aspect));
        shader.setVec3("uFogColor", fogColor);
        shader.setFloat("uFogStart", fogStart);
        shader.setFloat("uFogEnd", fogEnd);
        textures.bind(0);

        for (ChunkMesh mesh : meshes) {
            shader.setVec3("uChunkOffset",
                    (float) ((double) mesh.cx * Chunk.SIZE - camera.position.x),
                    (float) -camera.position.y,
                    (float) ((double) mesh.cz * Chunk.SIZE - camera.position.z));
            mesh.draw();
        }
    }

    public int chunkCount() { return meshes.size(); }
    public long triangleCount() { return triangleCount; }

    public void delete() {
        for (ChunkMesh mesh : meshes) {
            mesh.delete();
        }
        meshes.clear();
        textures.delete();
        shader.delete();
    }
}
