package ftminecraft.client.render;

import ftminecraft.world.Block;
import ftminecraft.world.Chunk;

import java.util.Arrays;

/**
 * Transforme un chunk en triangles. Seules les faces en contact avec un bloc non opaque sont émises.
 */
public final class ChunkMesher {

    // Décalage du voisin situé derrière chaque face.
    private static final int[] DX = {1, -1, 0, 0, 0, 0};
    private static final int[] DY = {0, 0, 1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 0, 0, 1, -1};

    // Les 4 coins de chaque face.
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

    private static final boolean[] ORE = new boolean[256];
    public static volatile boolean xray;

    static {
        for (int id = 0; id < Block.count(); id++) {
            Block block = Block.byId(id);
            OPAQUE[id] = block.opaque;
            ORE[id] = block.isOre();
            for (int face = 0; face < 6; face++) {
                TEXTURE_LAYER[id][face] = block == Block.AIR ? 0 : block.texture(face).ordinal();
            }
        }
    }

    private int[] vertices = new int[1 << 16];
    private int count;

    /**
     * Reconstruit le maillage du chunk.
     */
    public void build(Chunk chunk, Chunk xPos, Chunk xNeg, Chunk zPos, Chunk zNeg) {
        count = 0;
        int last = Chunk.SIZE - 1;
        int topY = chunk.topY();
        boolean oresOnly = xray;

        for (int y = 0; y <= topY; y++) {
            for (int z = 0; z < Chunk.SIZE; z++) {
                for (int x = 0; x < Chunk.SIZE; x++) {
                    int id = chunk.get(x, y, z);
                    if (id == 0 || (oresOnly && !ORE[id])) {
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
                        } else if (nx > last) {
                            neighbor = xPos.get(0, ny, nz);
                        } else if (nx < 0) {
                            neighbor = xNeg.get(last, ny, nz);
                        } else if (nz > last) {
                            neighbor = zPos.get(nx, ny, 0);
                        } else if (nz < 0) {
                            neighbor = zNeg.get(nx, ny, last);
                        } else {
                            neighbor = chunk.get(nx, ny, nz);
                        }
                        if (!OPAQUE[neighbor] || (oresOnly && !ORE[neighbor])) {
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
