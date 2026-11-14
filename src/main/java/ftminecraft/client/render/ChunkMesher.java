package ftminecraft.client.render;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;
import ftminecraft.world.World;

import java.util.Arrays;

/**
 * Transforme un chunk en triangles.
 */
public final class ChunkMesher {

    // Décalage du voisin situé derrière chaque face.
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    // Les 4 coins de chaque face, sens anti-horaire vu de l'extérieur, en partant du coin bas-gauche.
    private static final int[][] CORNERS = {
            {1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1}, // +X
            {0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0}, // -X
            {0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0}, // +Y
            {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, // -Y
            {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}, // +Z
            {1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0}, // -Z
    };

    // Deux triangles par quad.
    private static final int[] TRIANGLE_CORNERS = {0, 1, 2, 0, 2, 3};

    private static final boolean[] OPAQUE = new boolean[256];
    private static final int[][] TEXTURE_LAYER = new int[256][6];

    static {
        for (int id = 0; id < Block.count(); id++) {
            Block block = Block.byId(id);
            OPAQUE[id] = block.opaque;
            for (int face = 0; face < 6; face++) {
                TEXTURE_LAYER[id][face] = block == Block.AIR ? 0 : block.texture(face).ordinal();
            }
        }
    }

    private int[] vertices = new int[1 << 16];
    private int count;

    /** Reconstruit le maillage du chunk */
    public void build(World world, Chunk chunk) {
        count = 0;
        int baseX = chunk.cx * Chunk.SIZE;
        int baseZ = chunk.cz * Chunk.SIZE;
        int topY = chunk.topY();

        for (int y = 0; y <= topY; y++) {
            for (int z = 0; z < Chunk.SIZE; z++) {
                for (int x = 0; x < Chunk.SIZE; x++) {
                    int id = chunk.get(x, y, z);
                    if (id == 0) {
                        continue;
                    }
                    for (int face = 0; face < 6; face++) {
                        int nx = x + DX[face];
                        int ny = y + DY[face];
                        int nz = z + DZ[face];

                        int neighbor;
                        if (ny < 0) {
                            continue;
                        } else if (ny >= Chunk.HEIGHT) {
                            neighbor = 0;
                        } else if (nx >= 0 && nx < Chunk.SIZE && nz >= 0 && nz < Chunk.SIZE) {
                            neighbor = chunk.get(nx, ny, nz);
                        } else {
                            neighbor = world.blockId(baseX + nx, ny, baseZ + nz); // chunk voisin
                        }
                        if (!OPAQUE[neighbor]) {
                            quad(x, y, z, face, TEXTURE_LAYER[id][face]);
                        }
                    }
                }
            }
        }
    }

    private void quad(int x, int y, int z, int face, int layer) {
        if (count + 6 > vertices.length) {
            vertices = Arrays.copyOf(vertices, vertices.length * 2);
        }
        int[] corners = CORNERS[face];
        for (int corner : TRIANGLE_CORNERS) {
            int vx = x + corners[corner * 3];
            int vy = y + corners[corner * 3 + 1];
            int vz = z + corners[corner * 3 + 2];
            vertices[count++] = vx | (vy << 5) | (vz << 14) | (face << 19) | (corner << 22) | (layer << 24);
        }
    }

    public int[] vertices() { return vertices; }
    public int vertexCount() { return count; }
}
