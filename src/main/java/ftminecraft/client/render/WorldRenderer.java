package ftminecraft.client.render;

import ftminecraft.client.Camera;
import ftminecraft.engine.ShaderProgram;
import ftminecraft.world.Chunk;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL32.GL_DEPTH_CLAMP;

/** Possède les maillages des chunks sur le GPU et les dessine. */
public final class WorldRenderer {

    private static final float CHUNK_HALF_DIAGONAL = Chunk.SIZE * 0.7072f;
    private static final float WATER_ALPHA = 0.72f;

    private final ShaderProgram shader = new ShaderProgram("/shaders/chunk.vert", "/shaders/chunk.frag");
    private final ShaderProgram shadowShader = new ShaderProgram("/shaders/shadow.vert", "/shaders/shadow.frag");
    private final Frustum lightFrustum = new Frustum();
    private ShadowMap shadows;
    private int shadowChunks;
    private final BlockTextureArray textures = new BlockTextureArray();
    private final Map<Long, ChunkMesh> meshes = new HashMap<>();
    private final Frustum frustum = new Frustum();
    private final Matrix4f viewProjection = new Matrix4f();
    private final List<ChunkMesh> visibleWater = new ArrayList<>();
    private static final Comparator<ChunkMesh> FARTHEST_FIRST = (a, b) -> Float.compare(b.sortDistance, a.sortDistance);
    private final Vector3f lightDirection = new Vector3f(0, 1, 0);
    private final Vector3f lightColor = new Vector3f(0.5f);
    private final Vector3f ambient = new Vector3f(0.5f);

    private int drawnChunks;
    private long drawnTriangles;
    private long drawnCubes;

    /** Installe le maillage d'un chunk. */
    public void setMesh(Chunk chunk, int[] vertices, int vertexCount, int opaqueCount, int cubeCount) {
        removeMesh(chunk.key());
        if (vertexCount > 0) {
            meshes.put(chunk.key(), new ChunkMesh(chunk.cx, chunk.cz, chunk.topY(), vertices, vertexCount, opaqueCount,
                    cubeCount));
        }
    }

    public void removeMesh(long key) {
        ChunkMesh mesh = meshes.remove(key);
        if (mesh != null) {
            mesh.delete();
        }
    }

    /** Lumière à utiliser pour les prochains rendus */
    public void setLighting(Vector3fc direction, Vector3fc color, Vector3fc ambientColor) {
        lightDirection.set(direction);
        lightColor.set(color);
        ambient.set(ambientColor);
    }

    /** Dessine les blocs opaques vus du soleil dans la carte d'ombres */
    public void renderShadows(Camera camera, ShadowMap map) {
        shadows = map;
        shadowChunks = 0;
        if (map == null) {
            return;
        }
        lightFrustum.set(map.lightViewProjection());
        map.begin();
        shadowShader.bind();
        shadowShader.setMat4("uLightViewProjection", map.lightViewProjection());
        textures.bind(0);

        glEnable(GL_DEPTH_CLAMP);
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.5f, 3f);
        glDisable(GL_CULL_FACE);
        for (ChunkMesh mesh : meshes.values()) {
            float x = (float) ((double) mesh.cx * Chunk.SIZE - camera.position.x);
            float y = (float) -camera.position.y;
            float z = (float) ((double) mesh.cz * Chunk.SIZE - camera.position.z);
            if (!lightFrustum.intersectsBox(x, y, z, x + Chunk.SIZE, y + mesh.maxY + 1, z + Chunk.SIZE)) {
                continue;
            }
            shadowShader.setVec3("uChunkOffset", x, y, z);
            mesh.drawOpaque();
            shadowChunks++;
        }
        glEnable(GL_CULL_FACE);
        glDisable(GL_POLYGON_OFFSET_FILL);
        glDisable(GL_DEPTH_CLAMP);
        map.end();
    }

    public void renderOpaque(Camera camera, float aspect, Vector3f fogColor, float fogStart, float fogEnd,
                             float renderDistance) {
        viewProjection.set(camera.viewProjection(aspect));
        frustum.set(viewProjection);
        bindShader(fogColor, fogStart, fogEnd);
        shader.setFloat("uAlpha", 1f);

        drawnChunks = 1;
        drawnTriangles = 0;
        drawnCubes = 0;
        visibleWater.clear();
        float maxDistance = renderDistance + CHUNK_HALF_DIAGONAL;
        float maxDistanceSquared = maxDistance * maxDistance;

        for (ChunkMesh mesh : meshes.values()) {
            float x = (float) ((double) mesh.cx * Chunk.SIZE - camera.position.x);
            float y = (float) -camera.position.y;
            float z = (float) ((double) mesh.cz * Chunk.SIZE - camera.position.z);

            float centerX = x + Chunk.SIZE * 0.5f;
            float centerZ = z + Chunk.SIZE * 0.5f;
            float distanceSquared = centerX * centerX + centerZ * centerZ;
            if (distanceSquared > maxDistanceSquared) {
                continue; // trop loin
            }
            if (!frustum.intersectsBox(x, y, z, x + Chunk.SIZE, y + mesh.maxY + 1, z + Chunk.SIZE)) {
                continue; // hors champ
            }

            shader.setVec3("uChunkOffset", x, y, z);
            mesh.drawOpaque();
            drawnChunks++;
            drawnTriangles += mesh.triangleCount();
            drawnCubes += mesh.cubeCount();
            if (mesh.hasWater()) {
                mesh.sortDistance = distanceSquared;
                visibleWater.add(mesh);
            }
        }
    }

    /**
     * Dessine l'eau des chunks retenus par renderOpaque, du plus loin au plus proche, en transparence.
     */
    public void renderWater(Camera camera, Vector3f fogColor, float fogStart, float fogEnd) {
        if (visibleWater.isEmpty()) {
            return;
        }
        visibleWater.sort(FARTHEST_FIRST);
        bindShader(fogColor, fogStart, fogEnd);
        shader.setFloat("uAlpha", WATER_ALPHA);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glDisable(GL_CULL_FACE);
        for (ChunkMesh mesh : visibleWater) {
            shader.setVec3("uChunkOffset",
                    (float) ((double) mesh.cx * Chunk.SIZE - camera.position.x),
                    (float) -camera.position.y,
                    (float) ((double) mesh.cz * Chunk.SIZE - camera.position.z));
            mesh.drawWater();
        }
        glEnable(GL_CULL_FACE);
        glDepthMask(true);
        glDisable(GL_BLEND);
    }

    private void bindShader(Vector3f fogColor, float fogStart, float fogEnd) {
        shader.bind();
        shader.setMat4("uViewProjection", viewProjection);
        shader.setVec3("uFogColor", fogColor);
        shader.setFloat("uFogStart", fogStart);
        shader.setFloat("uFogEnd", fogEnd);
        shader.setVec3("uLightDirection", lightDirection);
        shader.setVec3("uLightColor", lightColor);
        shader.setVec3("uAmbient", ambient);
        shader.setInt("uTextures", 0);
        shader.setInt("uShadowMap", 1);
        textures.bind(0);
        if (shadows != null) {
            shadows.bindTexture(1);
            shader.setMat4("uShadowMatrix", shadows.shadowMatrix());
            shader.setFloat("uShadowTexel", 1f / ShadowMap.SIZE);
            shader.setFloat("uShadowStrength", 1f);
        } else {
            shader.setFloat("uShadowStrength", 0f);
        }
    }

    /** Lie le tableau de textures des blocs, pour les autres rendus. */
    public void bindTextures(int unit) {
        textures.bind(unit);
    }

    public int meshCount() { return meshes.size(); }
    /** Chunks réellement dessinés à la dernière image. */
    public int drawnChunks() { return drawnChunks; }
    public int shadowChunks() { return shadowChunks; }
    public long drawnTriangles() { return drawnTriangles; }
    public long drawnCubes() { return drawnCubes; }

    public void delete() {
        for (ChunkMesh mesh : meshes.values()) {
            mesh.delete();
        }
        meshes.clear();
        textures.delete();
        shadowShader.delete();
        shader.delete();
    }
}
